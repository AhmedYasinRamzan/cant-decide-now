import { useMemo, useState } from "react";

type Screen = "home" | "messages" | "tasks" | "settings" | "diagnostics";
type IconName =
  | "home"
  | "messages"
  | "tasks"
  | "settings"
  | "bell"
  | "check"
  | "chevron"
  | "search"
  | "assignment"
  | "quiz"
  | "exam"
  | "presentation"
  | "pulse"
  | "shield"
  | "battery"
  | "database"
  | "info"
  | "trash"
  | "code"
  | "download"
  | "refresh"
  | "clock"
  | "more"
  | "lock"
  | "close";

const iconPaths: Record<IconName, React.ReactNode> = {
  home: <><path d="m3 10 9-7 9 7"/><path d="M5 9v11h14V9M9 20v-6h6v6"/></>,
  messages: <><path d="M4 5.5A2.5 2.5 0 0 1 6.5 3h11A2.5 2.5 0 0 1 20 5.5v8a2.5 2.5 0 0 1-2.5 2.5H10l-5.5 4v-4A2.5 2.5 0 0 1 2 13.5v-8Z"/><path d="M7 8h10M7 12h6"/></>,
  tasks: <><path d="M9 5h11M9 12h11M9 19h11"/><path d="m3.5 5 1.2 1.2L7 3.8M3.5 12l1.2 1.2L7 10.8M3.5 19l1.2 1.2L7 17.8"/></>,
  settings: <><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.9l.1.1-2.8 2.8-.1-.1a1.7 1.7 0 0 0-1.9-.3 1.7 1.7 0 0 0-1 1.6v.2h-4V21a1.7 1.7 0 0 0-1-1.6 1.7 1.7 0 0 0-1.9.3l-.1.1L4.2 17l.1-.1a1.7 1.7 0 0 0 .3-1.9A1.7 1.7 0 0 0 3 14H2.8v-4H3a1.7 1.7 0 0 0 1.6-1 1.7 1.7 0 0 0-.3-1.9L4.2 7 7 4.2l.1.1A1.7 1.7 0 0 0 9 4.6a1.7 1.7 0 0 0 1-1.6v-.2h4V3a1.7 1.7 0 0 0 1 1.6 1.7 1.7 0 0 0 1.9-.3l.1-.1L19.8 7l-.1.1a1.7 1.7 0 0 0-.3 1.9 1.7 1.7 0 0 0 1.6 1h.2v4H21a1.7 1.7 0 0 0-1.6 1Z"/></>,
  bell: <><path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9"/><path d="M10 21h4"/></>,
  check: <path d="m5 12 4 4L19 6"/>,
  chevron: <path d="m9 18 6-6-6-6"/>,
  search: <><circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/></>,
  assignment: <><path d="M7 3h10v4H7z"/><path d="M6 5H4v16h16V5h-2M8 12h8M8 16h5"/></>,
  quiz: <><circle cx="12" cy="12" r="9"/><path d="M9.8 9a2.3 2.3 0 1 1 3.3 2.1c-.8.4-1.1.9-1.1 1.9M12 17h.01"/></>,
  exam: <><path d="m3 7 9-4 9 4-9 4Z"/><path d="M7 9v5c2.6 2 7.4 2 10 0V9M21 7v7"/></>,
  presentation: <><path d="M4 4h16v12H4zM8 20l4-4 4 4M12 16v4"/><path d="M8 12V9M12 12V7M16 12v-2"/></>,
  pulse: <path d="M3 12h4l2.2-6 4 12 2.2-6H21"/>,
  shield: <><path d="M12 3 5 6v5c0 4.5 2.8 8 7 10 4.2-2 7-5.5 7-10V6Z"/><path d="m9 12 2 2 4-5"/></>,
  battery: <><rect x="3" y="7" width="16" height="10" rx="2"/><path d="M21 10v4M6 10v4h9v-4Z"/></>,
  database: <><ellipse cx="12" cy="5" rx="8" ry="3"/><path d="M4 5v6c0 1.7 3.6 3 8 3s8-1.3 8-3V5M4 11v6c0 1.7 3.6 3 8 3s8-1.3 8-3v-6"/></>,
  info: <><circle cx="12" cy="12" r="9"/><path d="M12 11v6M12 7h.01"/></>,
  trash: <><path d="M4 7h16M9 3h6l1 4H8zM7 7l1 14h8l1-14M10 11v6M14 11v6"/></>,
  code: <><path d="m8 9-3 3 3 3M16 9l3 3-3 3M14 5l-4 14"/></>,
  download: <><path d="M12 3v12m0 0 4-4m-4 4-4-4"/><path d="M5 20h14"/></>,
  refresh: <><path d="M20 7v5h-5"/><path d="M4 17v-5h5"/><path d="M6.1 8A7 7 0 0 1 18.5 7M5.5 17A7 7 0 0 0 17.9 16"/></>,
  clock: <><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/></>,
  more: <><circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/></>,
  lock: <><rect x="5" y="10" width="14" height="11" rx="2"/><path d="M8 10V7a4 4 0 0 1 8 0v3"/></>,
  close: <path d="m6 6 12 12M18 6 6 18"/>,
};

function Icon({ name, size = 20, className = "" }: { name: IconName; size?: number; className?: string }) {
  return <svg className={className} width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{iconPaths[name]}</svg>;
}

function tap() {
  if ("vibrate" in navigator) navigator.vibrate(8);
}

function SectionTitle({ title, action, onAction }: { title: string; action?: string; onAction?: () => void }) {
  return <div className="section-title"><h2>{title}</h2>{action && <button onClick={onAction}>{action}<Icon name="chevron" size={14}/></button>}</div>;
}

function StatusPill({ label, tone = "green" }: { label: string; tone?: "green" | "orange" | "red" | "neutral" }) {
  return <span className={`status-pill ${tone}`}><i />{label}</span>;
}

const messages = [
  { id: 1, type: "Assignments", icon: "assignment" as IconName, group: "CS 301 • Software Engineering", sender: "Dr. Sana Ahmed", time: "10:42 AM", title: "Assignment 3 deadline extended", body: "The submission deadline is now Friday, 11:59 PM. Please upload your final repository link.", state: "Updated", unread: true },
  { id: 2, type: "Quizzes", icon: "quiz" as IconName, group: "Calculus II • Section B", sender: "Prof. Adeel Khan", time: "9:18 AM", title: "Quiz 4 tomorrow", body: "Quiz covers integration by parts and partial fractions. Bring your scientific calculator.", state: "New", unread: true },
  { id: 3, type: "Exams", icon: "exam" as IconName, group: "Database Systems", sender: "Class Representative", time: "Yesterday", title: "Midterm room confirmed", body: "Wednesday's midterm will be held in Block C, Room 204 at 2:00 PM.", state: "Bundled", unread: false },
  { id: 4, type: "Presentations", icon: "presentation" as IconName, group: "Professional Practices", sender: "Dr. Mariam Ali", time: "Mon", title: "Presentation sequence", body: "Groups 1–4 will present this Thursday. Each group has 12 minutes plus questions.", state: "Summary", unread: false },
  { id: 5, type: "Other", icon: "bell" as IconName, group: "CS Batch 2025", sender: "Student Affairs", time: "Sun", title: "Library hours updated", body: "The central library will remain open until 10 PM during midterm week.", state: "Captured", unread: false },
];

const tasks = [
  { id: 1, type: "Assignment", icon: "assignment" as IconName, title: "Software requirements document", course: "Software Engineering", due: "Today, 11:59 PM", urgency: "today", priority: "High" },
  { id: 2, type: "Quiz", icon: "quiz" as IconName, title: "Integration techniques", course: "Calculus II", due: "Tomorrow, 10:00 AM", urgency: "soon", priority: "Medium" },
  { id: 3, type: "Presentation", icon: "presentation" as IconName, title: "Ethics case study", course: "Professional Practices", due: "Thu, 14 Mar", urgency: "normal", priority: "Medium" },
  { id: 4, type: "Exam", icon: "exam" as IconName, title: "Database Systems midterm", course: "Database Systems", due: "Wed, 20 Mar", urgency: "normal", priority: "High" },
];

function Header({ eyebrow, title, back, action }: { eyebrow?: string; title: string; back?: () => void; action?: React.ReactNode }) {
  return <header className="page-header">
    <div className="header-copy">
      {back && <button className="back-button pressable" onClick={back} aria-label="Go back"><span>‹</span></button>}
      <div>{eyebrow && <p>{eyebrow}</p>}<h1>{title}</h1></div>
    </div>
    {action}
  </header>;
}

function Home({ navigate }: { navigate: (screen: Screen) => void }) {
  return <div className="screen">
    <Header eyebrow="Wednesday, 13 March" title="Good morning, Alex" action={<button className="avatar pressable" aria-label="Profile">AM</button>} />

    <button className="monitor-card pressable" onClick={() => navigate("diagnostics")}>
      <div className="monitor-top">
        <div className="live-orb"><Icon name="bell" size={22}/><span /></div>
        <div className="monitor-copy"><span>Monitoring active</span><strong>You're all caught up</strong></div>
        <Icon name="chevron" className="muted"/>
      </div>
      <div className="monitor-divider" />
      <div className="monitor-foot">
        <span><i className="dot green"/>Listener connected</span>
        <span>Last capture <b>2m ago</b></span>
      </div>
    </button>

    <div className="stats-grid">
      <div className="stat-card"><span>Captured</span><strong>1,284</strong><small>+18 today</small></div>
      <div className="stat-card warm"><span>Today</span><strong>7</strong><small>3 need attention</small></div>
    </div>

    <SectionTitle title="Academic overview" action="See all" onAction={() => navigate("tasks")} />
    <div className="overview-strip">
      <button onClick={() => navigate("tasks")} className="overview-item pressable"><span className="overview-icon red"><Icon name="assignment"/></span><b>2</b><small>Assignments</small></button>
      <button onClick={() => navigate("tasks")} className="overview-item pressable"><span className="overview-icon orange"><Icon name="quiz"/></span><b>1</b><small>Quiz</small></button>
      <button onClick={() => navigate("tasks")} className="overview-item pressable"><span className="overview-icon brown"><Icon name="exam"/></span><b>1</b><small>Exam</small></button>
    </div>

    <SectionTitle title="Recent captures" action="View all" onAction={() => navigate("messages")} />
    <div className="message-list compact">
      {messages.slice(0, 3).map(message => <MessageCard key={message.id} message={message} />)}
    </div>

    <button className="health-row pressable" onClick={() => navigate("diagnostics")}>
      <span className="health-icon"><Icon name="pulse"/></span>
      <span><b>System health</b><small>All services operating normally</small></span>
      <StatusPill label="Healthy" />
    </button>
  </div>;
}

function MessageCard({ message }: { message: typeof messages[number] }) {
  return <article className={`message-card pressable ${message.unread ? "unread" : ""}`} onClick={tap}>
    <div className={`message-type ${message.type.toLowerCase()}`}><Icon name={message.icon} size={19}/></div>
    <div className="message-main">
      <div className="message-meta"><span>{message.group}</span><time>{message.time}</time></div>
      <h3>{message.title}</h3>
      <p>{message.body}</p>
      <div className="message-footer"><span>{message.sender}</span><span className={`capture-state ${message.state.toLowerCase()}`}>{message.state}</span></div>
    </div>
  </article>;
}

function Messages() {
  const [filter, setFilter] = useState("All");
  const [query, setQuery] = useState("");
  const filters = ["All", "Assignments", "Quizzes", "Exams", "Presentations", "Other"];
  const shown = useMemo(() => messages.filter(m => (filter === "All" || m.type === filter) && `${m.title} ${m.body} ${m.group}`.toLowerCase().includes(query.toLowerCase())), [filter, query]);
  return <div className="screen">
    <Header eyebrow="1,284 notifications captured" title="Messages" action={<button className="icon-button pressable"><Icon name="more"/></button>} />
    <label className="search-field"><Icon name="search" size={19}/><input value={query} onChange={e => setQuery(e.target.value)} placeholder="Search messages, groups or senders" />{query && <button onClick={() => setQuery("")}><Icon name="close" size={16}/></button>}</label>
    <div className="filter-scroll">{filters.map(item => <button key={item} onClick={() => { tap(); setFilter(item); }} className={filter === item ? "active" : ""}>{item}</button>)}</div>
    <div className="results-label"><span>{shown.length} {shown.length === 1 ? "message" : "messages"}</span><span><i className="dot green"/>Capture live</span></div>
    <div className="message-list">{shown.map(message => <MessageCard key={message.id} message={message} />)}</div>
    {!shown.length && <div className="empty-state"><Icon name="search" size={28}/><h3>No messages found</h3><p>Try a different search or category.</p></div>}
  </div>;
}

function TaskCard({ task, done, toggle }: { task: typeof tasks[number]; done: boolean; toggle: () => void }) {
  return <article className={`task-card pressable ${done ? "done" : ""}`} onClick={toggle}>
    <button className="task-check" aria-label={done ? "Mark incomplete" : "Mark complete"}>{done && <Icon name="check" size={15}/>}</button>
    <div className="task-body">
      <div className="task-top"><span><Icon name={task.icon} size={15}/>{task.type}</span><span className={`priority ${task.priority.toLowerCase()}`}>{task.priority}</span></div>
      <h3>{task.title}</h3><p>{task.course}</p>
      <time className={task.urgency}><Icon name="clock" size={14}/>{task.due}</time>
    </div>
  </article>;
}

function Tasks() {
  const [view, setView] = useState("Upcoming");
  const [completed, setCompleted] = useState<number[]>([]);
  const toggle = (id: number) => { tap(); setCompleted(x => x.includes(id) ? x.filter(v => v !== id) : [...x, id]); };
  const visible = view === "Upcoming" ? tasks.filter(t => !completed.includes(t.id)) : tasks.filter(t => completed.includes(t.id));
  return <div className="screen">
    <Header eyebrow="4 responsibilities ahead" title="Academic tasks" action={<button className="icon-button pressable"><Icon name="more"/></button>} />
    <div className="segmented"><button className={view === "Upcoming" ? "active" : ""} onClick={() => setView("Upcoming")}>Upcoming <span>{tasks.length - completed.length}</span></button><button className={view === "Completed" ? "active" : ""} onClick={() => setView("Completed")}>Completed <span>{completed.length}</span></button></div>
    {view === "Upcoming" && <div className="deadline-callout"><div><span>Next deadline</span><strong>Due in 8 hours</strong></div><Icon name="clock"/></div>}
    <SectionTitle title={view === "Upcoming" ? "This week" : "Finished"} />
    <div className="task-list">{visible.map(task => <TaskCard key={task.id} task={task} done={completed.includes(task.id)} toggle={() => toggle(task.id)}/>)}</div>
    {!visible.length && <div className="empty-state"><span className="empty-check"><Icon name="check" size={28}/></span><h3>{view === "Completed" ? "Nothing completed yet" : "All clear"}</h3><p>{view === "Completed" ? "Completed work will appear here." : "You've completed all upcoming tasks."}</p></div>}
    {view === "Upcoming" && <><SectionTitle title="Later" /><div className="later-row"><span className="overview-icon brown"><Icon name="exam"/></span><span><b>Operating Systems final</b><small>28 March • 9:00 AM</small></span><Icon name="chevron" size={18}/></div></>}
  </div>;
}

function SettingsRow({ icon, title, detail, onClick, danger, toggle, enabled, badge }: { icon: IconName; title: string; detail?: string; onClick?: () => void; danger?: boolean; toggle?: boolean; enabled?: boolean; badge?: string }) {
  return <button className={`settings-row pressable ${danger ? "danger" : ""}`} onClick={onClick}>
    <span className="settings-icon"><Icon name={icon} size={19}/></span>
    <span className="settings-copy"><b>{title}</b>{detail && <small>{detail}</small>}</span>
    {badge && <StatusPill label={badge}/>}
    {toggle ? <span className={`switch ${enabled ? "on" : ""}`}><i/></span> : <Icon name="chevron" size={18} className="muted"/>}
  </button>;
}

function Settings({ navigate, openClear }: { navigate: (screen: Screen) => void; openClear: () => void }) {
  const [background, setBackground] = useState(true);
  return <div className="screen">
    <Header eyebrow="My Uni Groups" title="Settings" />
    <div className="settings-status"><div className="settings-status-icon"><Icon name="shield"/></div><div><StatusPill label="Protected & active"/><h3>Monitoring is ready</h3><p>Notification access is enabled and your listener is connected.</p></div></div>
    <SectionTitle title="Monitoring" />
    <div className="settings-group">
      <SettingsRow icon="bell" title="Notification access" detail="Permission granted" badge="On" />
      <SettingsRow icon="battery" title="Background operation" detail="Keep capture reliable" toggle enabled={background} onClick={() => { tap(); setBackground(!background); }} />
      <SettingsRow icon="pulse" title="Battery optimisation" detail="Unrestricted" />
    </div>
    <SectionTitle title="Privacy & data" />
    <div className="settings-group">
      <SettingsRow icon="lock" title="Privacy" detail="How your messages are handled" />
      <SettingsRow icon="database" title="Data management" detail="1,284 captures • 12.6 MB" />
      <SettingsRow icon="trash" title="Clear captured data" detail="Remove messages and extracted tasks" danger onClick={openClear} />
    </div>
    <SectionTitle title="Developer" />
    <div className="settings-group">
      <SettingsRow icon="code" title="Developer Diagnostics" detail="System health, statistics and logs" onClick={() => navigate("diagnostics")} />
    </div>
    <SectionTitle title="About" />
    <div className="settings-group"><SettingsRow icon="info" title="About My Uni Groups" detail="Version 1.4.2 (108)" /></div>
    <p className="settings-footer">Made for focused university life.<br/>Your messages stay on this device.</p>
  </div>;
}

const logs = [
  { time: "10:42:18", level: "INFO", tag: "CAPTURE", text: "Notification captured from an allowed package." },
  { time: "10:42:19", level: "INFO", tag: "EXTRACT", text: "Academic deadline identified and indexed." },
  { time: "09:18:04", level: "WARN", tag: "BUNDLE", text: "Summary notification expanded into 3 messages." },
  { time: "08:55:31", level: "INFO", tag: "LISTENER", text: "Connection heartbeat completed successfully." },
];

function Diagnostics({ back, toast }: { back: () => void; toast: (text: string) => void }) {
  return <div className="screen diagnostics">
    <Header eyebrow="Developer tools" title="Diagnostics" back={back} action={<button className="icon-button pressable" onClick={() => toast("Diagnostics refreshed")}><Icon name="refresh"/></button>} />
    <div className="diag-hero"><div className="diag-ring"><Icon name="pulse"/><span/></div><div><span>System health</span><h3>All systems operational</h3><p>Last checked just now</p></div></div>
    <SectionTitle title="System health" />
    <div className="diagnostic-table">
      <DiagRow label="Notification access" value="Granted" good/>
      <DiagRow label="Listener connection" value="Connected" good/>
      <DiagRow label="Database" value="Healthy • 12.6 MB" good/>
      <DiagRow label="Last successful capture" value="2 minutes ago" />
      <DiagRow label="Application" value="1.4.2 (108)" />
      <DiagRow label="Environment" value="Android 14 • Pixel 8" />
    </div>
    <SectionTitle title="Capture statistics" />
    <div className="diag-stats">
      <div><span>Total captured</span><strong>1,284</strong><small>Since 4 February</small></div>
      <div><span>Duplicates filtered</span><strong>316</strong><small>19.8% of events</small></div>
      <div><span>Updates processed</span><strong>84</strong><small>6 today</small></div>
      <div><span>Removals tracked</span><strong>27</strong><small>Last 30 days</small></div>
    </div>
    <div className="breakdown"><div><span>Capture status</span><b>98.7% successful</b></div><div className="breakdown-bar"><i/><i/><i/></div><div className="breakdown-legend"><span><i className="dot green"/>Captured 1,267</span><span><i className="dot orange"/>Summary 14</span><span><i className="dot red"/>Failed 3</span></div></div>
    <SectionTitle title="Recent events" action="View all" onAction={() => toast("Showing latest diagnostic events")} />
    <div className="logs">{logs.map((log, i) => <div className="log-row" key={i}><time>{log.time}</time><span className={`log-level ${log.level.toLowerCase()}`}>{log.level}</span><div><b>{log.tag}</b><p>{log.text}</p></div></div>)}</div>
    <SectionTitle title="Actions" />
    <div className="action-grid">
      <button className="secondary-button pressable" onClick={() => toast("Diagnostics exported securely")}><Icon name="download"/>Export diagnostics</button>
      <button className="secondary-button pressable" onClick={() => toast("Logs refreshed")}><Icon name="refresh"/>Refresh</button>
    </div>
    <button className="clear-logs pressable" onClick={() => toast("Diagnostic logs cleared")}><Icon name="trash"/>Clear diagnostic logs</button>
    <p className="sanitised"><Icon name="lock" size={13}/>Personal message content is excluded from diagnostic logs.</p>
  </div>;
}

function DiagRow({ label, value, good }: { label: string; value: string; good?: boolean }) {
  return <div><span>{label}</span><b className={good ? "good" : ""}>{good && <i className="dot green"/>}{value}</b></div>;
}

function BottomNav({ screen, navigate }: { screen: Screen; navigate: (screen: Screen) => void }) {
  const items: { id: Screen; label: string; icon: IconName }[] = [
    { id: "home", label: "Home", icon: "home" }, { id: "messages", label: "Messages", icon: "messages" },
    { id: "tasks", label: "Tasks", icon: "tasks" }, { id: "settings", label: "Settings", icon: "settings" },
  ];
  return <nav className="bottom-nav">{items.map(item => <button key={item.id} onClick={() => { tap(); navigate(item.id); }} className={screen === item.id || (screen === "diagnostics" && item.id === "settings") ? "active" : ""}><span><Icon name={item.icon}/></span><small>{item.label}</small></button>)}</nav>;
}

function ConfirmDialog({ close, confirm }: { close: () => void; confirm: () => void }) {
  return <div className="modal-layer" role="dialog" aria-modal="true"><button className="modal-scrim" onClick={close} aria-label="Close dialog"/><div className="bottom-sheet"><div className="sheet-handle"/><span className="dialog-icon"><Icon name="trash"/></span><h2>Clear captured data?</h2><p>This removes all captured messages and extracted tasks from this device. Diagnostic settings won't be affected.</p><button className="destructive-button pressable" onClick={confirm}>Clear all data</button><button className="cancel-button pressable" onClick={close}>Cancel</button></div></div>;
}

export default function App() {
  const [screen, setScreen] = useState<Screen>("home");
  const [dialog, setDialog] = useState(false);
  const [toast, setToast] = useState("");
  const navigate = (next: Screen) => { setScreen(next); window.scrollTo({ top: 0, behavior: "smooth" }); };
  const notify = (text: string) => { setToast(text); window.setTimeout(() => setToast(""), 2400); };
  return <main className="app-shell">
    <div className="phone">
      <div className="status-bar"><span>9:41</span><div><span className="signal"/><span className="wifi">⌁</span><span className="battery-mini"/></div></div>
      <div className="screen-transition" key={screen}>
        {screen === "home" && <Home navigate={navigate}/>}
        {screen === "messages" && <Messages/>}
        {screen === "tasks" && <Tasks/>}
        {screen === "settings" && <Settings navigate={navigate} openClear={() => setDialog(true)}/>}
        {screen === "diagnostics" && <Diagnostics back={() => navigate("settings")} toast={notify}/>}
      </div>
      {screen !== "diagnostics" && <BottomNav screen={screen} navigate={navigate}/>}
      {toast && <div className="toast"><Icon name="check" size={17}/>{toast}</div>}
      {dialog && <ConfirmDialog close={() => setDialog(false)} confirm={() => { setDialog(false); notify("Captured data cleared"); }}/>}
    </div>
  </main>;
}
