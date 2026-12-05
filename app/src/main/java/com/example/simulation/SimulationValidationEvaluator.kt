package com.example.simulation

import com.example.data.model.AcademicItemOrigin
import com.example.data.model.AcademicItemStatus
import com.example.data.model.SourceRelationType

/**
 * Deterministic evaluator comparing expected ground-truth items against actual items produced
 * by the real Stage 2 extraction & processing pipeline.
 *
 * Matching Rules (documented and deterministic):
 * 1. Candidate eligibility: an (expected, actual) pair is eligible if actual.title contains
 *    expected.titleContains (case-insensitive), OR actual.anchorKey appears inside
 *    expected.titleContains (case-insensitive), OR actual.details contains expected.titleContains.
 * 2. Structured scoring for 1-to-1 greedy bipartite matching:
 *    +4 exact itemType match, +2 exact isActionableTask match,
 *    +2 exact dueDateLocal match (when checkDueDate=true), +1 exact status match,
 *    +1 direct title substring match. Ties break deterministically by (expectedIndex, actual.id).
 * 3. Metric classification:
 *    - Unmatched expected item => FN (MISSED_ITEM).
 *    - Unmatched actual item => FP (UNEXPECTED_ITEM).
 *    - Matched pair with exact itemType & isActionableTask => TP.
 *    - Matched pair with wrong itemType or isActionableTask => CATEGORY_MISMATCH / ACTIONABILITY_MISMATCH
 *      (counted as both FP and FN in precision/recall, and tracked distinctly from MISSED_ITEM).
 * 4. Date/time & review-state checks are evaluated independently on matched pairs; null expected
 *    dates/times NEVER permit fabricated predictions.
 * 5. Zero denominators return null rates (never NaN or artificial 1.0).
 */
object SimulationValidationEvaluator {

    data class EvaluationOutput(
        val itemComparisons: List<ItemComparisonResult>,
        val metrics: ValidationMetrics,
        val mismatches: List<ValidationMismatch>
    )

    fun evaluate(
        scenario: SimulationScenario,
        actualItems: List<ActualExtractedItemSnapshot>,
        actualCapturedNotificationCount: Int,
        actualSourceRecordCount: Int
    ): EvaluationOutput {
        val mismatches = mutableListOf<ValidationMismatch>()
        val comparisons = mutableListOf<ItemComparisonResult>()

        // 1. Deterministic maximum-cardinality, maximum-weight 1-to-1 bipartite matching
        // (avoids greedy misassignment when multiple expected items have overlapping eligible actuals)
        val matchedExpected = computeOptimalBipartiteMatching(scenario.expectedItems, actualItems)
        val matchedActual = matchedExpected.values.toSet()

        var truePositives = 0
        var falsePositives = 0
        var falseNegatives = 0
        var categoryMismatchCount = 0
        var missedItemCount = 0
        var unexpectedItemCount = 0

        var categoryMatchedTotal = 0
        var actionabilityMatchedTotal = 0
        var dueDateCheckedTotal = 0
        var dueDateMatchedTotal = 0
        var explicitDueTimeCheckedTotal = 0
        var explicitDueTimeMatchedTotal = 0
        var missingDueTimeCheckedTotal = 0
        var missingDueTimeMatchedTotal = 0
        var reviewCheckedTotal = 0
        var reviewMatchedTotal = 0

        var duplicateDetectionPassed = true
        var followUpLinkingPassed = true
        var deadlineAndCancellationPassed = true
        var userEditProtectionPassed = true
        var sourceTraceabilityPassed = true

        val editedTargets = scenario.steps.filterIsInstance<SimulationStep.ManualEditItem>()

        // 2. Evaluate matched & missed expected items
        scenario.expectedItems.forEachIndexed { expIdx, expected ->
            val actIdx = matchedExpected[expIdx]
            if (actIdx == null) {
                falseNegatives++
                missedItemCount++
                val miss = ValidationMismatch(
                    kind = MismatchKind.MISSED_ITEM,
                    expectedId = expected.id,
                    expectedValue = "${expected.expectedType.name} ('${expected.titleContains}')",
                    actualValue = null,
                    explanation = "Expected academic item '${expected.id}' (${expected.expectedType.name}, matching '${expected.titleContains}') was not extracted."
                )
                mismatches.add(miss)
                comparisons.add(
                    ItemComparisonResult(
                        expectedId = expected.id,
                        actualItemId = null,
                        matched = false,
                        categoryMatched = false,
                        actionabilityMatched = false,
                        statusMatched = false,
                        dueDateChecked = expected.checkDueDate,
                        dueDateMatched = if (expected.checkDueDate) false else null,
                        dueTimeChecked = expected.checkDueTime,
                        dueTimeMatched = if (expected.checkDueTime) false else null,
                        reviewStateChecked = expected.expectedNeedsReview != null || expected.expectedReviewReason != null,
                        reviewStateMatched = if (expected.expectedNeedsReview != null || expected.expectedReviewReason != null) false else null,
                        followUpChecked = expected.expectedSourceRelations.isNotEmpty() || expected.expectedMinSourceCount > 1,
                        followUpMatched = if (expected.expectedSourceRelations.isNotEmpty() || expected.expectedMinSourceCount > 1) false else null,
                        sourceTraceabilityPassed = false,
                        mismatches = listOf(miss)
                    )
                )
                return@forEachIndexed
            }

            val actual = actualItems[actIdx]
            val item = actual.item
            val itemMismatches = mutableListOf<ValidationMismatch>()

            val typeOk = item.itemType == expected.expectedType.name
            val actionableOk = item.isActionableTask == expected.expectedActionable
            if (!typeOk) {
                itemMismatches.add(
                    ValidationMismatch(
                        kind = MismatchKind.CATEGORY_MISMATCH,
                        expectedId = expected.id,
                        actualItemId = item.id,
                        expectedValue = expected.expectedType.name,
                        actualValue = item.itemType,
                        explanation = "Item '${expected.id}' matched '${item.title}' but was classified as ${item.itemType} instead of ${expected.expectedType.name}."
                    )
                )
            }
            if (!actionableOk) {
                itemMismatches.add(
                    ValidationMismatch(
                        kind = MismatchKind.ACTIONABILITY_MISMATCH,
                        expectedId = expected.id,
                        actualItemId = item.id,
                        expectedValue = expected.expectedActionable.toString(),
                        actualValue = item.isActionableTask.toString(),
                        explanation = "Item '${expected.id}' had isActionableTask=${item.isActionableTask} instead of ${expected.expectedActionable}."
                    )
                )
            }
            if (typeOk) categoryMatchedTotal++
            if (actionableOk) actionabilityMatchedTotal++
            if (typeOk && actionableOk) {
                truePositives++
            } else {
                categoryMismatchCount++
                falsePositives++
                falseNegatives++
            }

            // Status check (covers cancellations & completions)
            val statusOk = item.status == expected.expectedStatus.name
            if (!statusOk) {
                if (expected.expectedStatus == AcademicItemStatus.CANCELLED) {
                    deadlineAndCancellationPassed = false
                }
                itemMismatches.add(
                    ValidationMismatch(
                        kind = MismatchKind.STATUS_MISMATCH,
                        expectedId = expected.id,
                        actualItemId = item.id,
                        expectedValue = expected.expectedStatus.name,
                        actualValue = item.status,
                        explanation = "Item '${expected.id}' had status ${item.status} instead of ${expected.expectedStatus.name}."
                    )
                )
            }

            // Date & explicit/missing time checks (strict: null expected never allows fabricated prediction)
            var dueDateOk: Boolean? = null
            var dueTimeOk: Boolean? = null
            if (expected.checkDueDate) {
                dueDateCheckedTotal++
                val dateMatches = item.dueDateLocal == expected.expectedDueDateLocal &&
                    (expected.expectedDueDateKind == null || item.dueDateKind == expected.expectedDueDateKind.name)
                dueDateOk = dateMatches
                if (dateMatches) {
                    dueDateMatchedTotal++
                } else {
                    if (SourceRelationType.DEADLINE_UPDATE in expected.expectedSourceRelations) {
                        deadlineAndCancellationPassed = false
                    }
                    itemMismatches.add(
                        ValidationMismatch(
                            kind = MismatchKind.DUE_DATE_MISMATCH,
                            expectedId = expected.id,
                            actualItemId = item.id,
                            expectedValue = "${expected.expectedDueDateLocal} (${expected.expectedDueDateKind?.name ?: "ANY_KIND"})",
                            actualValue = "${item.dueDateLocal} (${item.dueDateKind})",
                            explanation = "Item '${expected.id}' due date mismatch: expected ${expected.expectedDueDateLocal} (${expected.expectedDueDateKind ?: "any"}) but got ${item.dueDateLocal} (${item.dueDateKind})."
                        )
                    )
                }
            }
            if (expected.checkDueTime) {
                val timeMatches = item.dueTimeLocal == expected.expectedDueTimeLocal
                dueTimeOk = timeMatches
                if (expected.expectedDueTimeLocal != null) {
                    explicitDueTimeCheckedTotal++
                    if (timeMatches) explicitDueTimeMatchedTotal++
                } else {
                    missingDueTimeCheckedTotal++
                    if (timeMatches) missingDueTimeMatchedTotal++
                }
                if (!timeMatches) {
                    if (SourceRelationType.DEADLINE_UPDATE in expected.expectedSourceRelations) {
                        deadlineAndCancellationPassed = false
                    }
                    itemMismatches.add(
                        ValidationMismatch(
                            kind = MismatchKind.DUE_TIME_MISMATCH,
                            expectedId = expected.id,
                            actualItemId = item.id,
                            expectedValue = expected.expectedDueTimeLocal ?: "null",
                            actualValue = item.dueTimeLocal ?: "null",
                            explanation = "Item '${expected.id}' due time mismatch: expected ${expected.expectedDueTimeLocal} but got ${item.dueTimeLocal}."
                        )
                    )
                }
            }

            // Review-state check
            val checkReview = expected.expectedNeedsReview != null || expected.expectedReviewReason != null
            var reviewOk: Boolean? = null
            if (checkReview) {
                reviewCheckedTotal++
                val flagOk = expected.expectedNeedsReview == null || item.needsReview == expected.expectedNeedsReview
                val reasonOk = expected.expectedReviewReason == null || item.reviewReason == expected.expectedReviewReason.name
                reviewOk = flagOk && reasonOk
                if (reviewOk) {
                    reviewMatchedTotal++
                } else {
                    itemMismatches.add(
                        ValidationMismatch(
                            kind = MismatchKind.REVIEW_STATE_MISMATCH,
                            expectedId = expected.id,
                            actualItemId = item.id,
                            expectedValue = "needsReview=${expected.expectedNeedsReview}, reason=${expected.expectedReviewReason?.name}",
                            actualValue = "needsReview=${item.needsReview}, reason=${item.reviewReason}",
                            explanation = "Item '${expected.id}' review state mismatch: expected (needsReview=${expected.expectedNeedsReview}, reason=${expected.expectedReviewReason?.name}) but got (needsReview=${item.needsReview}, reason=${item.reviewReason})."
                        )
                    )
                }
            }

            // Follow-up relationships & minimum source links
            val checkFollowUp = expected.expectedSourceRelations.isNotEmpty() || expected.expectedMinSourceCount > 1
            var followUpOk: Boolean? = null
            if (checkFollowUp) {
                val actualRelations = actual.linkedSources.map { it.relationType }.toSet()
                val missingRelations = expected.expectedSourceRelations.filter { it.name !in actualRelations }
                val countOk = actual.linkedSources.size >= expected.expectedMinSourceCount
                followUpOk = missingRelations.isEmpty() && countOk
                if (!countOk) {
                    duplicateDetectionPassed = false
                    followUpLinkingPassed = false
                    itemMismatches.add(
                        ValidationMismatch(
                            kind = MismatchKind.DUPLICATE_COUNT_MISMATCH,
                            expectedId = expected.id,
                            actualItemId = item.id,
                            expectedValue = ">=${expected.expectedMinSourceCount} linked sources",
                            actualValue = "${actual.linkedSources.size} linked sources",
                            explanation = "Item '${expected.id}' expected at least ${expected.expectedMinSourceCount} linked source records, got ${actual.linkedSources.size}."
                        )
                    )
                }
                if (missingRelations.isNotEmpty()) {
                    followUpLinkingPassed = false
                    if (SourceRelationType.DEADLINE_UPDATE in missingRelations || SourceRelationType.CANCELLATION in missingRelations) {
                        deadlineAndCancellationPassed = false
                    }
                    itemMismatches.add(
                        ValidationMismatch(
                            kind = MismatchKind.FOLLOW_UP_RELATION_MISSING,
                            expectedId = expected.id,
                            actualItemId = item.id,
                            expectedValue = expected.expectedSourceRelations.map { it.name }.sorted().joinToString(","),
                            actualValue = actualRelations.sorted().joinToString(","),
                            explanation = "Item '${expected.id}' missing expected follow-up source relation(s): ${missingRelations.joinToString { it.name }}."
                        )
                    )
                }
            }

            // User-edit protection verification if a ManualEditItem targeted this item
            val matchingEdit = editedTargets.lastOrNull { edit ->
                item.title.contains(edit.targetTitleContains, ignoreCase = true) ||
                    expected.titleContains.contains(edit.targetTitleContains, ignoreCase = true)
            }
            if (matchingEdit != null) {
                val dueProtected = !matchingEdit.updateDueDate ||
                    (item.dueDateLocal == matchingEdit.newDueDateLocal && item.dueTimeLocal == matchingEdit.newDueTimeLocal)
                val statusProtected = matchingEdit.newStatus == null || item.status == matchingEdit.newStatus.name
                val editFlagOk = item.isUserEdited
                if (!dueProtected || !statusProtected || !editFlagOk) {
                    userEditProtectionPassed = false
                    itemMismatches.add(
                        ValidationMismatch(
                            kind = MismatchKind.USER_EDIT_PROTECTION_FAILED,
                            expectedId = expected.id,
                            actualItemId = item.id,
                            expectedValue = "isUserEdited=true, due=${matchingEdit.newDueDateLocal} ${matchingEdit.newDueTimeLocal}",
                            actualValue = "isUserEdited=${item.isUserEdited}, due=${item.dueDateLocal} ${item.dueTimeLocal}",
                            explanation = "User-edited fields on '${expected.id}' were not preserved after follow-up notifications."
                        )
                    )
                }
            }

            // Authoritative source traceability check for extracted items
            val traceOk = if (item.originType == AcademicItemOrigin.WHATSAPP_EXTRACTED.name) {
                actual.linkedSources.isNotEmpty() && actual.linkedSources.all { src ->
                    val srcKey = WhatsAppTranscriptAnonymizer.sourceKeyForMessage(
                        groupName = src.groupName,
                        sender = src.senderName,
                        timestampMs = src.messageTimestamp
                    )
                    src.groupName.isNotBlank() &&
                        src.senderName.isNotBlank() &&
                        src.messageText.isNotBlank() &&
                        (src.messageTimestamp > 0L || srcKey in scenario.invalidTimestampSourceKeys)
                }
            } else {
                true
            }
            if (!traceOk) {
                sourceTraceabilityPassed = false
                itemMismatches.add(
                    ValidationMismatch(
                        kind = MismatchKind.SOURCE_TRACEABILITY_INCOMPLETE,
                        expectedId = expected.id,
                        actualItemId = item.id,
                        expectedValue = "non-empty linked source with group, sender, message, timestamp",
                        actualValue = "${actual.linkedSources.size} linked sources",
                        explanation = "Extracted item '${expected.id}' is missing complete authoritative source traceability."
                    )
                )
            }

            mismatches.addAll(itemMismatches)
            comparisons.add(
                ItemComparisonResult(
                    expectedId = expected.id,
                    actualItemId = item.id,
                    matched = true,
                    categoryMatched = typeOk,
                    actionabilityMatched = actionableOk,
                    statusMatched = statusOk,
                    dueDateChecked = expected.checkDueDate,
                    dueDateMatched = dueDateOk,
                    dueTimeChecked = expected.checkDueTime,
                    dueTimeMatched = dueTimeOk,
                    reviewStateChecked = checkReview,
                    reviewStateMatched = reviewOk,
                    followUpChecked = checkFollowUp,
                    followUpMatched = followUpOk,
                    sourceTraceabilityPassed = traceOk,
                    mismatches = itemMismatches
                )
            )
        }

        // 3. Evaluate unmatched actual items (False Positives — excluding context-only unreviewed sources)
        actualItems.forEachIndexed { actIdx, actual ->
            if (actIdx !in matchedActual) {
                val fromUnreviewedOnly = scenario.unreviewedSourceKeys.isNotEmpty() &&
                    actual.linkedSources.isNotEmpty() &&
                    actual.linkedSources.all { src ->
                        WhatsAppTranscriptAnonymizer.sourceKeyForMessage(
                            groupName = src.groupName,
                            sender = src.senderName,
                            timestampMs = src.messageTimestamp
                        ) in scenario.unreviewedSourceKeys
                    }
                if (fromUnreviewedOnly) {
                    return@forEachIndexed
                }
                falsePositives++
                unexpectedItemCount++
                val fpMismatch = ValidationMismatch(
                    kind = MismatchKind.UNEXPECTED_ITEM,
                    expectedId = null,
                    actualItemId = actual.item.id,
                    expectedValue = null,
                    actualValue = "${actual.item.itemType} ('${actual.item.title}')",
                    explanation = "Unexpected item '${actual.item.title}' (${actual.item.itemType}, actionable=${actual.item.isActionableTask}) was extracted."
                )
                mismatches.add(fpMismatch)
                comparisons.add(
                    ItemComparisonResult(
                        expectedId = null,
                        actualItemId = actual.item.id,
                        matched = false,
                        categoryMatched = null,
                        actionabilityMatched = null,
                        statusMatched = null,
                        dueDateChecked = false,
                        dueDateMatched = null,
                        dueTimeChecked = false,
                        dueTimeMatched = null,
                        reviewStateChecked = false,
                        reviewStateMatched = null,
                        followUpChecked = false,
                        followUpMatched = null,
                        sourceTraceabilityPassed = null,
                        mismatches = listOf(fpMismatch)
                    )
                )
            }
        }

        // 4. Scenario-level guards (forbidden leaks, source-record cap, post-clear captured count)
        for (forbidden in scenario.forbiddenTitleSubstrings) {
            val leaked = actualItems.firstOrNull { it.item.title.contains(forbidden, ignoreCase = true) }
            if (leaked != null) {
                mismatches.add(
                    ValidationMismatch(
                        kind = MismatchKind.FORBIDDEN_ITEM_LEAKED,
                        actualItemId = leaked.item.id,
                        expectedValue = "no item containing '$forbidden'",
                        actualValue = leaked.item.title,
                        explanation = "Forbidden noise/item leaked into academic_items: '${leaked.item.title}' matched '$forbidden'."
                    )
                )
            }
        }

        scenario.expectedMaxAcademicSourceRecords?.let { maxSources ->
            if (actualSourceRecordCount > maxSources) {
                sourceTraceabilityPassed = false
                mismatches.add(
                    ValidationMismatch(
                        kind = MismatchKind.SOURCE_RECORD_COUNT_EXCEEDED,
                        expectedValue = "<= $maxSources source records",
                        actualValue = "$actualSourceRecordCount source records",
                        explanation = "Expected at most $maxSources authoritative source records (orphan cleanup / dedup), found $actualSourceRecordCount."
                    )
                )
            }
        }

        scenario.expectedCapturedNotificationsAfterRun?.let { expectedCaptured ->
            if (actualCapturedNotificationCount != expectedCaptured) {
                mismatches.add(
                    ValidationMismatch(
                        kind = MismatchKind.CAPTURED_COUNT_MISMATCH,
                        expectedValue = expectedCaptured.toString(),
                        actualValue = actualCapturedNotificationCount.toString(),
                        explanation = "Expected $expectedCaptured captured_notifications after run, found $actualCapturedNotificationCount."
                    )
                )
            }
        }

        val matchedCount = matchedExpected.size
        val metrics = ValidationMetrics(
            truePositives = truePositives,
            falsePositives = falsePositives,
            falseNegatives = falseNegatives,
            matchedPairs = matchedCount,
            categoryMismatchCount = categoryMismatchCount,
            missedItemCount = missedItemCount,
            unexpectedItemCount = unexpectedItemCount,
            categoryAccuracy = RatioMetric(categoryMatchedTotal, matchedCount),
            actionabilityAccuracy = RatioMetric(actionabilityMatchedTotal, matchedCount),
            dueDateAccuracy = RatioMetric(dueDateMatchedTotal, dueDateCheckedTotal),
            explicitDueTimeAccuracy = RatioMetric(explicitDueTimeMatchedTotal, explicitDueTimeCheckedTotal),
            missingDueTimeAccuracy = RatioMetric(missingDueTimeMatchedTotal, missingDueTimeCheckedTotal),
            reviewStateAccuracy = RatioMetric(reviewMatchedTotal, reviewCheckedTotal),
            duplicateDetectionPassed = duplicateDetectionPassed,
            followUpLinkingPassed = followUpLinkingPassed,
            deadlineAndCancellationPassed = deadlineAndCancellationPassed,
            userEditProtectionPassed = userEditProtectionPassed,
            sourceTraceabilityPassed = sourceTraceabilityPassed
        )

        return EvaluationOutput(
            itemComparisons = comparisons,
            metrics = metrics,
            mismatches = mismatches
        )
    }

    fun aggregate(reports: List<ScenarioRunReport>): ValidationMetrics {
        if (reports.isEmpty()) {
            return ValidationMetrics(
                truePositives = 0,
                falsePositives = 0,
                falseNegatives = 0,
                matchedPairs = 0,
                categoryMismatchCount = 0,
                missedItemCount = 0,
                unexpectedItemCount = 0,
                categoryAccuracy = RatioMetric(0, 0),
                actionabilityAccuracy = RatioMetric(0, 0),
                dueDateAccuracy = RatioMetric(0, 0),
                explicitDueTimeAccuracy = RatioMetric(0, 0),
                missingDueTimeAccuracy = RatioMetric(0, 0),
                reviewStateAccuracy = RatioMetric(0, 0),
                duplicateDetectionPassed = true,
                followUpLinkingPassed = true,
                deadlineAndCancellationPassed = true,
                userEditProtectionPassed = true,
                sourceTraceabilityPassed = true
            )
        }
        return ValidationMetrics(
            truePositives = reports.sumOf { it.metrics.truePositives },
            falsePositives = reports.sumOf { it.metrics.falsePositives },
            falseNegatives = reports.sumOf { it.metrics.falseNegatives },
            matchedPairs = reports.sumOf { it.metrics.matchedPairs },
            categoryMismatchCount = reports.sumOf { it.metrics.categoryMismatchCount },
            missedItemCount = reports.sumOf { it.metrics.missedItemCount },
            unexpectedItemCount = reports.sumOf { it.metrics.unexpectedItemCount },
            categoryAccuracy = RatioMetric(
                matched = reports.sumOf { it.metrics.categoryAccuracy.matched },
                total = reports.sumOf { it.metrics.categoryAccuracy.total }
            ),
            actionabilityAccuracy = RatioMetric(
                matched = reports.sumOf { it.metrics.actionabilityAccuracy.matched },
                total = reports.sumOf { it.metrics.actionabilityAccuracy.total }
            ),
            dueDateAccuracy = RatioMetric(
                matched = reports.sumOf { it.metrics.dueDateAccuracy.matched },
                total = reports.sumOf { it.metrics.dueDateAccuracy.total }
            ),
            explicitDueTimeAccuracy = RatioMetric(
                matched = reports.sumOf { it.metrics.explicitDueTimeAccuracy.matched },
                total = reports.sumOf { it.metrics.explicitDueTimeAccuracy.total }
            ),
            missingDueTimeAccuracy = RatioMetric(
                matched = reports.sumOf { it.metrics.missingDueTimeAccuracy.matched },
                total = reports.sumOf { it.metrics.missingDueTimeAccuracy.total }
            ),
            reviewStateAccuracy = RatioMetric(
                matched = reports.sumOf { it.metrics.reviewStateAccuracy.matched },
                total = reports.sumOf { it.metrics.reviewStateAccuracy.total }
            ),
            duplicateDetectionPassed = reports.all { it.metrics.duplicateDetectionPassed },
            followUpLinkingPassed = reports.all { it.metrics.followUpLinkingPassed },
            deadlineAndCancellationPassed = reports.all { it.metrics.deadlineAndCancellationPassed },
            userEditProtectionPassed = reports.all { it.metrics.userEditProtectionPassed },
            sourceTraceabilityPassed = reports.all { it.metrics.sourceTraceabilityPassed }
        )
    }

    /**
     * Exact deterministic maximum-cardinality, maximum-weight bipartite matching via successive
     * shortest-path (SPFA) min-cost max-flow on the eligible (expected, actual) graph.
     * Each eligible edge has weight (1000 + score) so cardinality is maximized first and
     * structured score second, eliminating greedy misassignment on overlapping candidates.
     */
    private fun computeOptimalBipartiteMatching(
        expectedItems: List<ExpectedAcademicItemAssertion>,
        actualItems: List<ActualExtractedItemSnapshot>
    ): Map<Int, Int> {
        val n = expectedItems.size
        val m = actualItems.size
        if (n == 0 || m == 0) return emptyMap()

        val source = 0
        val expOffset = 1
        val actOffset = 1 + n
        val sink = 1 + n + m
        val totalNodes = sink + 1

        data class Edge(val to: Int, val rev: Int, var cap: Int, val cost: Int)
        val graph = Array(totalNodes) { mutableListOf<Edge>() }

        fun addEdge(u: Int, v: Int, cap: Int, cost: Int) {
            val fwd = Edge(v, graph[v].size, cap, cost)
            val bwd = Edge(u, graph[u].size, 0, -cost)
            graph[u].add(fwd)
            graph[v].add(bwd)
        }

        for (i in 0 until n) {
            addEdge(source, expOffset + i, 1, 0)
        }
        for (j in 0 until m) {
            addEdge(actOffset + j, sink, 1, 0)
        }
        // Order actuals deterministically by actual.item.id for stable tie-breaking
        val orderedActualIndices = actualItems.indices.sortedBy { actualItems[it].item.id }
        for (i in 0 until n) {
            for (j in orderedActualIndices) {
                if (isEligibleMatch(expectedItems[i], actualItems[j])) {
                    val weight = 1000 + computeMatchScore(expectedItems[i], actualItems[j])
                    addEdge(expOffset + i, actOffset + j, 1, -weight)
                }
            }
        }

        val inf = Int.MAX_VALUE / 4
        while (true) {
            val dist = IntArray(totalNodes) { inf }
            val parentNode = IntArray(totalNodes) { -1 }
            val parentEdge = IntArray(totalNodes) { -1 }
            val inQueue = BooleanArray(totalNodes)
            val queue = ArrayDeque<Int>()
            dist[source] = 0
            queue.add(source)
            inQueue[source] = true

            while (queue.isNotEmpty()) {
                val u = queue.removeFirst()
                inQueue[u] = false
                for (edgeIdx in graph[u].indices) {
                    val e = graph[u][edgeIdx]
                    if (e.cap > 0 && dist[u] + e.cost < dist[e.to]) {
                        dist[e.to] = dist[u] + e.cost
                        parentNode[e.to] = u
                        parentEdge[e.to] = edgeIdx
                        if (!inQueue[e.to]) {
                            queue.add(e.to)
                            inQueue[e.to] = true
                        }
                    }
                }
            }

            if (dist[sink] >= 0) break

            var cur = sink
            while (cur != source) {
                val p = parentNode[cur]
                val eIdx = parentEdge[cur]
                val e = graph[p][eIdx]
                e.cap -= 1
                graph[cur][e.rev].cap += 1
                cur = p
            }
        }

        val result = linkedMapOf<Int, Int>()
        for (i in 0 until n) {
            val u = expOffset + i
            for (e in graph[u]) {
                if (e.to in actOffset until sink && e.cap == 0) {
                    result[i] = e.to - actOffset
                    break
                }
            }
        }
        return result
    }

    private fun isEligibleMatch(
        expected: ExpectedAcademicItemAssertion,
        actual: ActualExtractedItemSnapshot
    ): Boolean {
        val needle = expected.titleContains.trim()
        if (needle.isEmpty()) return false
        if (actual.item.title.contains(needle, ignoreCase = true)) return true
        val anchor = actual.item.anchorKey?.trim()
        if (!anchor.isNullOrEmpty() && needle.contains(anchor, ignoreCase = true)) return true
        val details = actual.item.details
        if (!details.isNullOrBlank() && details.contains(needle, ignoreCase = true)) return true
        return false
    }

    private fun computeMatchScore(
        expected: ExpectedAcademicItemAssertion,
        actual: ActualExtractedItemSnapshot
    ): Int {
        var score = 0
        if (actual.item.itemType == expected.expectedType.name) score += 4
        if (actual.item.isActionableTask == expected.expectedActionable) score += 2
        if (expected.checkDueDate && actual.item.dueDateLocal == expected.expectedDueDateLocal) score += 2
        if (actual.item.status == expected.expectedStatus.name) score += 1
        if (actual.item.title.contains(expected.titleContains, ignoreCase = true)) score += 1
        return score
    }

    private data class ScoredPair(
        val expectedIndex: Int,
        val actualIndex: Int,
        val score: Int,
        val actualId: Long
    )
}
