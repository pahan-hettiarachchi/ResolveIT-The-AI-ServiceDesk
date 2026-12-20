import { useState, useEffect, type FormEvent } from "react";
import { api } from "./api";

type Role = "ADMIN" | "TECHNICIAN" | "EMPLOYEE";
type Session = { token: string; name: string; role: Role; id: number };
type Ticket = {
  id: number; title: string; description: string; category: string;
  status: string; priority: string; reporter: string;
  technician: string | null; assigned_to: number | null;
  due_at: string; created_at: string; resolved_at: string | null;
};
type Technician = { id: number; name: string; email: string };
type History = { action: string; actor: string; created_at: string };
type Article = { id: number; title: string; content: string };

const categories = ["NETWORK","HARDWARE","SOFTWARE","ACCESS","SECURITY","OTHER"];
const statuses = ["OPEN","IN_PROGRESS","RESOLVED","CLOSED"];
const nice = (value: string) => value.replaceAll("_"," ").toLowerCase();
const date = (value: string) => new Date(value).toLocaleString();
const complete = (t: Ticket) => ["RESOLVED","CLOSED"].includes(t.status);
const overdue = (t: Ticket) => !complete(t) && Date.now() > Date.parse(t.due_at);

function Login({ onLogin }: { onLogin: (s: Session) => void }) {
  const [register,setRegister] = useState(false);
  const [name,setName] = useState("");
  const [email,setEmail] = useState("");
  const [password,setPassword] = useState("");
  const [message,setMessage] = useState("");
  const [busy,setBusy] = useState(false);

  async function submit(e: FormEvent) {
    e.preventDefault(); setBusy(true); setMessage("");
    try {
      if (register) {
        await api("/auth/register","","POST",{name,email,password});
        setRegister(false); setMessage("Account created. Sign in.");
      } else {
        onLogin(await api<Session>("/auth/login","","POST",{email,password}));
      }
    } catch (e) { setMessage(String((e as Error).message)); }
    finally { setBusy(false); }
  }

  return <main className="login">
    <section className="login-hero">
      <div className="brand"><span>R</span> ResolveIT</div>
      <h1>Better support.<br/>Less downtime.</h1>
      <p>One workspace for reporting, tracking and resolving IT issues.</p>
    </section>
    <section className="login-panel">
      <form onSubmit={submit} className="panel form">
        <h2>{register ? "Create employee account" : "Welcome back"}</h2>
        {register && <label>Name<input required maxLength={100} value={name}
          onChange={e=>setName(e.target.value)}/></label>}
        <label>Email<input required type="email" value={email}
          onChange={e=>setEmail(e.target.value)}/></label>
        <label>Password<input required type="password"
          minLength={register?12:1} maxLength={72} value={password}
          onChange={e=>setPassword(e.target.value)}/></label>
        {message && <p role="status">{message}</p>}
        <button disabled={busy}>{busy?"Please wait...":register?"Register":"Sign in"}</button>
        <button type="button" className="secondary"
          onClick={()=>{setRegister(!register);setMessage("");}}>
          {register?"Back to sign in":"Create employee account"}
        </button>
      </form>
    </section>
  </main>;
}

export default function App() {
  const [session,setSession] = useState<Session|null>(null);
  const [page,setPage] = useState("Overview");
  const [tickets,setTickets] = useState<Ticket[]>([]);
  const [techs,setTechs] = useState<Technician[]>([]);
  const [articles,setArticles] = useState<Article[]>([]);
  const [history,setHistory] = useState<History[]>([]);
  const [selected,setSelected] = useState<number|null>(null);
  const [query,setQuery] = useState("");
  const [filter,setFilter] = useState("ALL");
  const [message,setMessage] = useState("");
  const [busy,setBusy] = useState(false);
  const [title,setTitle] = useState("");
  const [description,setDescription] = useState("");
  const [priority,setPriority] = useState("MEDIUM");
  const [assignee,setAssignee] = useState("");
  const [articleTitle,setArticleTitle] = useState("");
  const [articleContent,setArticleContent] = useState("");
  const ticket = tickets.find(t=>t.id===selected);

  async function refresh(s: Session) {
    const data = await api<Ticket[]>("/tickets",s.token);
    setTickets(data);
    setArticles(await api<Article[]>("/articles",s.token));
    if(s.role==="ADMIN") setTechs(await api<Technician[]>("/technicians",s.token));
  }

  useEffect(()=>{
    if(!session) return;
    refresh(session).catch(e=>setMessage(e.message));
  },[session]);

  function signOut() {
    setSession(null);setTickets([]);setArticles([]);setTechs([]);
    setHistory([]);setSelected(null);setMessage("");setPage("Overview");
    setQuery("");setFilter("ALL");setTitle("");setDescription("");
    setAssignee("");setPriority("MEDIUM");setArticleTitle("");setArticleContent("");
  }

  if (!session) return <Login onLogin={setSession}/>;
  const s = session;
  const staff = s.role !== "EMPLOYEE";

  async function selectTicket(id: number) {
    setSelected(id);setAssignee("");setHistory([]);setMessage("");
    try { setHistory(await api<History[]>("/tickets/"+id+"/history",s.token)); }
    catch(e) {setMessage((e as Error).message);}
  }

  async function mutate(path: string, method: string, body: unknown) {
    setBusy(true);setMessage("");
    try {
      await api(path,s.token,method,body);
      await refresh(s);
      if(selected!==null)
        setHistory(await api<History[]>("/tickets/"+selected+"/history",s.token));
      setMessage("Saved successfully.");
      return true;
    } catch(e) {setMessage((e as Error).message);return false;}
    finally {setBusy(false);}
  }

  async function createTicket(e: FormEvent) {
    e.preventDefault();
    if(await mutate("/tickets","POST",{title,description,priority})) {
      setTitle("");setDescription("");setPage("Tickets");setSelected(null);
    }
  }

  const filtered = tickets.filter(t=>
    (filter==="ALL" || t.status===filter) &&
    [t.title,t.description,t.category,String(t.id)].join(" ").toLowerCase()
      .includes(query.toLowerCase()));
  const finished = tickets.filter(complete);
  const onTime = finished.filter(t=>t.resolved_at &&
    Date.parse(t.resolved_at)<=Date.parse(t.due_at));
  const nav = ["Overview","Tickets",...(staff?[]:["New ticket"]),"Knowledge base"];

  return <div className="layout">
    <aside>
      <div className="brand"><span>R</span> ResolveIT</div>
      <nav>{nav.map(n=><button key={n} className={page===n?"active":""}
        onClick={()=>{setPage(n);setSelected(null);setMessage("");}}>{n}</button>)}</nav>
      <div className="account"><strong>{s.name}</strong>
        <small>{nice(s.role)}</small><button onClick={signOut}>Sign out</button></div>
    </aside>
    <main className="workspace">
      <header><div><small>IT SERVICE MANAGEMENT</small><h1>{page}</h1></div>
        <button className="secondary" disabled={busy}
          onClick={()=>refresh(s).catch(e=>setMessage(e.message))}>Refresh</button>
      </header>
      {message && <div role="status" className="notice">{message}</div>}

      {page==="Overview" && <>
        <div className="metrics">
          {[["Total tickets",tickets.length],["Active",tickets.length-finished.length],
            ["Resolved / closed",finished.length],["Overdue",tickets.filter(overdue).length]]
            .map(([label,n])=><div className="panel metric" key={label}>
              <small>{label}</small><strong>{n}</strong></div>)}
        </div>
        <div className="overview-grid">
          <section className="panel"><h2>Tickets by category</h2>
            {categories.map(c=>{
              const count=tickets.filter(t=>t.category===c).length;
              return <div className="bar-row" key={c}><span>{nice(c)}</span>
                <progress value={count} max={Math.max(1,tickets.length)}/>
                <b>{count}</b></div>;
            })}
          </section>
          <section className="panel"><h2>SLA performance</h2>
            <div className="big-number">{finished.length?
              Math.round(onTime.length/finished.length*100)+"%":"N/A"}</div>
            <p>Resolved within deadline: {onTime.length} of {finished.length}</p>
            <p className="muted">Counts only tickets visible to your role.</p>
          </section>
        </div>
        <section className="panel"><h2>Recent tickets</h2>
          {tickets.slice(0,5).map(t=><button className="list-button" key={t.id}
            onClick={()=>{setPage("Tickets");void selectTicket(t.id);}}>
            #{t.id} · {t.title} <span className="pill">{nice(t.status)}</span>
          </button>)}
          {tickets.length===0 && <p>No tickets yet.</p>}
        </section>
      </>}

      {page==="New ticket" && <form className="panel form" onSubmit={createTicket}>
        <h2>Describe your IT issue</h2><p>AI suggests the category; staff can review it.</p>
        <label>Title<input required maxLength={150} value={title}
          onChange={e=>setTitle(e.target.value)}/></label>
        <label>Description<textarea required maxLength={3000} rows={6}
          value={description} onChange={e=>setDescription(e.target.value)}/></label>
        <label>Requested priority<select value={priority}
          onChange={e=>setPriority(e.target.value)}>
          {["LOW","MEDIUM","HIGH","CRITICAL"].map(p=>
            <option key={p} value={p}>{nice(p)}</option>)}</select></label>
        <button disabled={busy}>Submit ticket</button>
      </form>}

      {page==="Tickets" && <>
        <section className="panel">
          <div className="filters"><input placeholder="Search tickets"
            value={query} onChange={e=>setQuery(e.target.value)}/>
            <select value={filter} onChange={e=>setFilter(e.target.value)}>
              <option value="ALL">All statuses</option>
              {statuses.map(v=><option key={v} value={v}>{nice(v)}</option>)}
            </select></div>
          <div className="table-wrap"><table><thead><tr>
            {["ID","Title","Category","Priority","Status","SLA"].map(h=>
              <th key={h}>{h}</th>)}</tr></thead><tbody>
            {filtered.map(t=><tr key={t.id}>
              <td>#{t.id}</td><td><button className="link"
                onClick={()=>selectTicket(t.id)}>{t.title}</button></td>
              <td>{nice(t.category)}</td><td>{nice(t.priority)}</td>
              <td><span className="pill">{nice(t.status)}</span></td>
              <td>{complete(t)?"Done":overdue(t)?"Overdue":"Active"}</td>
            </tr>)}</tbody></table></div>
          {!filtered.length && <p>No matching tickets.</p>}
        </section>
        {ticket && <section className="panel details">
          <h2>#{ticket.id} · {ticket.title}</h2>
          <p>{ticket.description}</p>
          <p>Reporter: {ticket.reporter} | Technician: {ticket.technician||"Unassigned"}</p>
          <p>Deadline: {date(ticket.due_at)}</p>
          <div className="filters">
            {s.role==="ADMIN" && !complete(ticket) && <>
              <select value={assignee} onChange={e=>setAssignee(e.target.value)}>
                <option value="">Choose technician</option>
                {techs.map(t=><option key={t.id} value={t.id}>{t.name} ({t.email})</option>)}
              </select>
              <button disabled={busy||!assignee} onClick={()=>mutate(
                "/tickets/"+ticket.id+"/assign","PATCH",{technicianId:Number(assignee)})}>
                Assign</button></>}
            {staff && <select aria-label="Review category" value={ticket.category}
              disabled={busy} onChange={e=>mutate("/tickets/"+ticket.id+"/category",
                "PATCH",{category:e.target.value})}>
              {categories.map(c=><option key={c} value={c}>{nice(c)}</option>)}
            </select>}
            {((staff && ticket.status==="OPEN" && ticket.assigned_to!==null) ||
              (staff && ticket.status==="IN_PROGRESS") ||
              (!staff && ticket.status==="RESOLVED")) &&
              <button disabled={busy} onClick={()=>mutate(
                "/tickets/"+ticket.id+"/status","PATCH",{status:
                  ticket.status==="OPEN"?"IN_PROGRESS":
                  ticket.status==="IN_PROGRESS"?"RESOLVED":"CLOSED"})}>
                {ticket.status==="OPEN"?"Start work":
                  ticket.status==="IN_PROGRESS"?"Mark resolved":"Confirm and close"}
              </button>}
          </div>
          <h3>Activity history</h3>
          {history.map((h,i)=><div className="activity" key={i}>
            <strong>{h.action}</strong><small>{h.actor} · {date(h.created_at)}</small>
          </div>)}
        </section>}
      </>}

      {page==="Knowledge base" && <>
        {s.role==="ADMIN" && <form className="panel form" onSubmit={async e=>{
          e.preventDefault();if(await mutate("/articles","POST",
            {title:articleTitle,content:articleContent})) {
            setArticleTitle("");setArticleContent("");
          }
        }}><h2>Add support article</h2>
          <label>Title<input required maxLength={150} value={articleTitle}
            onChange={e=>setArticleTitle(e.target.value)}/></label>
          <label>Solution<textarea required maxLength={5000} value={articleContent}
            onChange={e=>setArticleContent(e.target.value)}/></label>
          <button disabled={busy}>Publish article</button></form>}
        {articles.map(a=><article className="panel" key={a.id}>
          <h2>{a.title}</h2><p>{a.content}</p></article>)}
      </>}
    </main>
  </div>;
}
