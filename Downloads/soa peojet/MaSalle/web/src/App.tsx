import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { api, json } from './api';
import type {
  Booking,
  Conversation,
  ChatMessage,
  NotificationItem,
  Role,
  Room,
  StatsResponse,
  UserView,
} from './types';

type Page =
  | 'dashboard'
  | 'rooms'
  | 'bookings'
  | 'calendar'
  | 'chat'
  | 'notifications'
  | 'profile'
  | 'settings'
  | 'ownerRooms'
  | 'ownerRequests'
  | 'ownerBookings'
  | 'adminUsers'
  | 'adminRooms'
  | 'adminBookings'
  | 'adminAudit';

const ROOM_TYPES = ['AMPHITHEATER', 'CLASSROOM', 'MEETING_ROOM', 'LAB', 'CONFERENCE_ROOM'];
const ROLE_LABELS: Record<Role, string> = { USER: 'Utilisateur', OWNER: 'Propriétaire', ADMIN: 'Administrateur' };

function nameOf(user: UserView | null): string {
  if (!user) return '';
  return user.fullName || `${user.firstName || ''} ${user.lastName || ''}`.trim() || user.email;
}

function fmt(value?: string | null): string {
  if (!value) return '—';
  return value.replace('T', ' ').slice(0, 16);
}

function Status({ value }: { value?: string }) {
  return <span className={`status status-${(value || '').toLowerCase()}`}>{value || '—'}</span>;
}

function StatCard({ title, value, hint }: { title: string; value: string | number; hint?: string }) {
  return <div className="card stat"><span className="muted">{title}</span><strong>{value}</strong>{hint && <small>{hint}</small>}</div>;
}

function Login({ onLogin }: { onLogin: (user: UserView, token: string) => void }) {
  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [form, setForm] = useState({ firstName: '', lastName: '', email: '', password: '', phone: '', role: 'USER' as 'USER' | 'OWNER' });
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const set = (key: keyof typeof form, value: string) => setForm((old) => ({ ...old, [key]: value }));

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    setBusy(true); setError('');
    try {
      const response = await api<{ token: string; user: UserView }>(mode === 'login' ? '/auth/login' : '/auth/register', {
        method: 'POST',
        body: json(mode === 'login'
          ? { email: form.email, password: form.password }
          : { ...form, phone: form.phone || undefined }),
      });
      onLogin(response.user, response.token);
    } catch (ex) {
      setError(ex instanceof Error ? ex.message : String(ex));
    } finally { setBusy(false); }
  }

  return <div className="auth-shell">
    <section className="auth-hero">
      <h1>MaSalle</h1>
      <p>Gestion intelligente des salles. Réservations, confirmations, chat et notifications sur un serveur central.</p>
      <div className="role-list"><span>USER</span><span>OWNER</span><span>ADMIN</span></div>
    </section>
    <form className="card auth-form" onSubmit={submit}>
      <div className="tabs">
        <button type="button" className={mode === 'login' ? 'active' : ''} onClick={() => setMode('login')}>Connexion</button>
        <button type="button" className={mode === 'register' ? 'active' : ''} onClick={() => setMode('register')}>Inscription</button>
      </div>
      {mode === 'register' && <>
        <label>Prénom<input value={form.firstName} onChange={(e) => set('firstName', e.target.value)} required /></label>
        <label>Nom<input value={form.lastName} onChange={(e) => set('lastName', e.target.value)} required /></label>
      </>}
      <label>E-mail<input type="email" value={form.email} onChange={(e) => set('email', e.target.value)} required /></label>
      <label>Mot de passe<input type="password" value={form.password} onChange={(e) => set('password', e.target.value)} required minLength={8} /></label>
      {mode === 'register' && <>
        <label>Téléphone<input value={form.phone} onChange={(e) => set('phone', e.target.value)} /></label>
        <label>Rôle<select value={form.role} onChange={(e) => set('role', e.target.value)}><option value="USER">Utilisateur</option><option value="OWNER">Propriétaire</option></select></label>
      </>}
      {error && <div className="error" role="alert">{error}</div>}
      <button className="primary" disabled={busy}>{busy ? 'Chargement…' : mode === 'login' ? 'Se connecter' : 'Créer mon compte'}</button>
      <p className="muted">Compte démo : admin@masalle.local / Admin123!</p>
    </form>
  </div>;
}

function Dashboard({ user, role }: { user: UserView; role: Role }) {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [rooms, setRooms] = useState<Room[]>([]);
  const [stats, setStats] = useState<StatsResponse>({});
  const [notifications, setNotifications] = useState<NotificationItem[]>([]);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    const load = async () => {
      try {
        const [roomData, notificationData] = await Promise.all([api<Room[]>('/rooms'), api<NotificationItem[]>('/notifications')]);
        if (!active) return;
        setRooms(roomData); setNotifications(notificationData); setError('');
        if (role === 'ADMIN') {
          const [bookingData, statsData] = await Promise.all([api<Booking[]>('/admin/bookings'), api<StatsResponse>('/admin/stats')]);
          if (active) { setBookings(bookingData); setStats(statsData); }
        } else if (role === 'OWNER') {
          const data = await api<Booking[]>('/owner/bookings'); if (active) setBookings(data);
        } else {
          const data = await api<Booking[]>('/my/bookings'); if (active) setBookings(data);
        }
      } catch (ex) { if (active) setError(ex instanceof Error ? ex.message : String(ex)); }
    };
    void load();
    return () => { active = false; };
  }, [role]);

  const pending = bookings.filter((b) => b.status === 'PENDING').length;
  const accepted = bookings.filter((b) => b.status === 'ACCEPTED' || b.status === 'CONFIRMED').length;
  const cancelled = bookings.filter((b) => b.status === 'CANCELLED').length;

  return <>
    <h1>Bonjour, {nameOf(user)}</h1>
    <p className="muted">Espace {ROLE_LABELS[role]} · données SQLite centrales, temps réel JMS/RMI.</p>
    {error && <div className="error">{error}</div>}
    <div className="grid stats">
      {role === 'ADMIN' ? <>
        <StatCard title="Utilisateurs" value={stats.totalUsers ?? 0} hint={`${stats.admins ?? 0} admins`} />
        <StatCard title="Salles" value={stats.totalRooms ?? rooms.length} hint={`${stats.availableRooms ?? 0} disponibles`} />
        <StatCard title="Réservations" value={stats.totalBookings ?? bookings.length} hint={`${stats.pendingRequests ?? pending} en attente`} />
        <StatCard title="Notifications non lues" value={stats.unreadNotifications ?? notifications.filter((n) => !n.read).length} />
      </> : <>
        <StatCard title="Salles" value={rooms.length} />
        <StatCard title="En attente" value={pending} />
        <StatCard title="Confirmées / acceptées" value={accepted} />
        <StatCard title="Annulées / refusées" value={cancelled + bookings.filter((b) => b.status === 'REFUSED').length} />
      </>}
    </div>
    <section className="card"><h2>Activité récente</h2><BookingTable bookings={bookings.slice(0, 8)} /></section>
  </>;
}

function BookingTable({ bookings, actions }: { bookings: Booking[]; actions?: (booking: Booking) => React.ReactNode }) {
  if (bookings.length === 0) return <p className="muted">Aucune réservation.</p>;
  return <div className="table-wrap"><table><thead><tr><th>Salle</th><th>Titre</th><th>Demandeur</th><th>Début</th><th>Fin</th><th>Participants</th><th>Statut</th>{actions && <th>Actions</th>}</tr></thead>
    <tbody>{bookings.map((b) => <tr key={b.id}>
      <td>{b.roomName || b.roomId}</td><td>{b.title || '—'}</td><td>{b.requesterName || b.organizer || '—'}</td><td>{fmt(b.startDateTime)}</td><td>{fmt(b.endDateTime)}</td><td>{b.participants ?? '—'}</td><td><Status value={b.status} /></td>{actions && <td className="actions">{actions(b)}</td>}
    </tr>)}</tbody></table></div>;
}

function Catalogue({ user }: { user: UserView }) {
  const [rooms, setRooms] = useState<Room[]>([]);
  const [query, setQuery] = useState('');
  const [type, setType] = useState('');
  const [minCapacity, setMinCapacity] = useState(0);
  const [selected, setSelected] = useState<Room | null>(null);
  const [error, setError] = useState('');
  const [form, setForm] = useState({ title: '', organizer: nameOf(user), startDateTime: '', endDateTime: '', participants: 1 });
  const [availability, setAvailability] = useState<{ available?: boolean; message?: string } | null>(null);

  useEffect(() => { api<Room[]>('/rooms').then(setRooms).catch((e) => setError(e.message)); }, []);
  const filtered = useMemo(() => rooms.filter((room) =>
    `${room.name} ${room.location || ''} ${room.equipment || ''}`.toLowerCase().includes(query.toLowerCase())
    && (!type || room.roomType === type)
    && (room.capacity || 0) >= minCapacity), [rooms, query, type, minCapacity]);

  async function checkSlotAvailability() {
    if (!selected || !form.startDateTime || !form.endDateTime) { setAvailability({ available: false, message: 'Renseigne début et fin.' }); return; }
    setError('');
    try {
      const params = new URLSearchParams({ startDateTime: form.startDateTime, endDateTime: form.endDateTime });
      const result = await api<{ available?: boolean; message?: string }>(`/rooms/${selected.id}/availability?${params}`);
      setAvailability(result);
    } catch (ex) { setAvailability({ available: false, message: ex instanceof Error ? ex.message : String(ex) }); }
  }

  async function reserve(event: React.FormEvent) {
    event.preventDefault(); if (!selected) return; setError('');
    try {
      await api('/my/bookings', { method: 'POST', body: json({ ...form, roomId: selected.id }) });
      setForm({ title: '', organizer: nameOf(user), startDateTime: '', endDateTime: '', participants: 1 }); setSelected(null); setError('Réservation créée (PENDING).');
    } catch (ex) { setError(ex instanceof Error ? ex.message : String(ex)); }
  }

  return <>
    <h1>Catalogue des salles</h1>
    <div className="filters card">
      <input placeholder="Rechercher salle, lieu, équipement" value={query} onChange={(e) => setQuery(e.target.value)} />
      <select value={type} onChange={(e) => setType(e.target.value)}><option value="">Tous types</option>{ROOM_TYPES.map((t) => <option key={t}>{t}</option>)}</select>
      <input type="number" min={0} placeholder="Capacité min." value={minCapacity} onChange={(e) => setMinCapacity(Number(e.target.value))} />
    </div>
    {error && <div className="error">{error}</div>}
    <div className="room-grid">{filtered.map((room) => <article className="card room-card" key={room.id}>
      <div className="room-card-head"><h3>{room.name}</h3><span>{room.capacity ?? '?'} places</span></div>
      <p className="muted">{room.location || 'Lieu non précisé'}</p><p>{room.equipment || 'Aucun équipement listé'}</p>
      <small>{room.roomType || 'Salle'} · {room.status || 'AVAILABLE'}</small>
      <button className="primary" onClick={() => { setAvailability(null); setSelected(room); }}>Voir disponibilités / réserver</button>
    </article>)}</div>
    {selected && <div className="modal-backdrop" onClick={() => setSelected(null)}><form className="card modal" onClick={(e) => e.stopPropagation()} onSubmit={reserve}>
      <h2>Réserver {selected.name}</h2><p className="muted">Capacité {selected.capacity}. Les conflits et règles sont vérifiés côté serveur.</p>
      <label>Titre<input required value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} /></label>
      <label>Organisateur<input required minLength={2} value={form.organizer} onChange={(e) => setForm({ ...form, organizer: e.target.value })} /></label>
      <label>Début<input type="datetime-local" required value={form.startDateTime} onChange={(e) => setForm({ ...form, startDateTime: e.target.value })} /></label>
      <label>Fin<input type="datetime-local" required value={form.endDateTime} onChange={(e) => setForm({ ...form, endDateTime: e.target.value })} /></label>
      <label>Participants<input type="number" min={1} max={selected.capacity || 1} required value={form.participants} onChange={(e) => setForm({ ...form, participants: Number(e.target.value) })} /></label>
      <button type="button" onClick={() => void checkSlotAvailability()}>Vérifier la disponibilité</button>
      {availability && <p className={availability.available ? 'success' : 'error'} role="status">{availability.message || (availability.available ? 'Disponible' : 'Indisponible')}</p>}
      <div className="actions"><button type="button" onClick={() => setSelected(null)}>Annuler</button><button className="primary">Créer la demande</button></div>
    </form></div>}
  </>;
}

function MyBookings() {
  const [bookings, setBookings] = useState<Booking[]>([]); const [error, setError] = useState('');
  const reload = useCallback(() => api<Booking[]>('/my/bookings').then(setBookings).catch((e) => setError(e.message)), []);
  useEffect(() => { void reload(); }, [reload]);
  async function cancel(id: number) { try { await api(`/my/bookings/${id}`, { method: 'DELETE' }); await reload(); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }
  return <><h1>Mes réservations</h1>{error && <div className="error">{error}</div>}<BookingTable bookings={bookings} actions={(b) => <button onClick={() => void cancel(b.id)}>Annuler</button>} /></>;
}

function CalendarView({ bookings }: { bookings: Booking[] }) {
  const groups = bookings.reduce<Record<string, Booking[]>>((acc, booking) => {
    const day = (booking.startDateTime || 'Sans date').slice(0, 10); acc[day] ||= []; acc[day].push(booking); return acc;
  }, {});
  return Object.keys(groups).sort().map((day) => <section className="card" key={day}><h3>{day}</h3><BookingTable bookings={groups[day]} /></section>);
}

function CalendarPage({ role }: { role: Role }) {
  const [bookings, setBookings] = useState<Booking[]>([]); const [error, setError] = useState('');
  useEffect(() => { api<Booking[]>(role === 'OWNER' ? '/owner/bookings' : role === 'ADMIN' ? '/admin/bookings' : '/my/bookings').then(setBookings).catch((e) => setError(e.message)); }, [role]);
  return <><h1>Calendrier</h1><p className="muted">Agenda réel des réservations ; sélection multi-vues simplifiée.</p>{error && <div className="error">{error}</div>}<CalendarView bookings={bookings} /></>;
}

function Chat({ user }: { user: UserView }) {
  const [users, setUsers] = useState<UserView[]>([]); const [conversations, setConversations] = useState<Conversation[]>([]);
  const [selected, setSelected] = useState<Conversation | null>(null); const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [target, setTarget] = useState(''); const [body, setBody] = useState(''); const [error, setError] = useState('');

  const reloadConversations = useCallback(async () => {
    const data = await api<Conversation[]>('/chat/conversations'); setConversations(data);
    return data;
  }, []);

  const reloadMessages = useCallback(async (conversationId: number) => {
    const data = await api<ChatMessage[]>(`/chat/conversations/${conversationId}/messages?limit=500`); setMessages(data);
  }, []);

  useEffect(() => { api<UserView[]>('/chat/users').then(setUsers).catch((e) => setError(e.message)); void reloadConversations().catch((e) => setError(e.message)); }, [reloadConversations]);
  useEffect(() => {
    const timer = window.setInterval(() => { void reloadConversations().catch(() => undefined); if (selected) void reloadMessages(selected.id).catch(() => undefined); }, 3000);
    return () => window.clearInterval(timer);
  }, [selected, reloadConversations, reloadMessages]);

  async function openConversation(conversation: Conversation) {
    setSelected(conversation); setError(''); await reloadMessages(conversation.id); await api(`/chat/conversations/${conversation.id}/read`, { method: 'POST' }); await reloadConversations();
  }
  async function startPrivate() {
    if (!target) return; setError('');
    try { const r = await api<{ conversationId: number }>('/chat/conversations/private', { method: 'POST', body: json({ userId: Number(target) }) }); const convs = await reloadConversations(); const conv = convs.find((c) => c.id === r.conversationId); if (conv) await openConversation(conv); } catch (e) { setError(e instanceof Error ? e.message : String(e)); }
  }
  async function send(event: React.FormEvent) { event.preventDefault(); if (!selected || !body.trim()) return; const keep = body; setBody(''); try { await api(`/chat/conversations/${selected.id}/messages`, { method: 'POST', body: json({ content: keep.trim() }) }); await reloadMessages(selected.id); await reloadConversations(); } catch (e) { setBody(keep); setError(e instanceof Error ? e.message : String(e)); } }

  return <><h1>Chat</h1>{error && <div className="error">{error}</div>}
    <div className="chat-layout"><aside className="card">
      <div className="new-chat"><select value={target} onChange={(e) => setTarget(e.target.value)}><option value="">Contacter…</option>{users.filter((u) => u.id !== user.id).map((u) => <option key={u.id} value={u.id}>{nameOf(u)}</option>)}</select><button onClick={() => void startPrivate()}>Discuter</button></div>
      <div className="conversation-list">{conversations.map((conversation) => <button key={conversation.id} className={selected?.id === conversation.id ? 'selected' : ''} onClick={() => void openConversation(conversation)}><strong>{conversation.type === 'BOOKING' ? `Réservation #${conversation.bookingId}` : 'Privé'}</strong><span>{conversation.lastMessagePreview || 'Aucun message'}</span>{conversation.unreadCount > 0 && <b>{conversation.unreadCount}</b>}</button>)}</div>
    </aside><section className="card chat-main"><div className="messages">{messages.map((m) => <div key={m.id ?? `${m.senderId}-${m.sentAt}-${m.body}`} className={m.senderId === user.id ? 'mine' : 'theirs'}><small>{m.senderName} · {fmt(m.sentAt)}</small><p>{m.body}</p></div>)}{messages.length === 0 && <p className="muted">Sélectionne une conversation.</p>}</div>
      <form onSubmit={send} className="composer"><input value={body} onChange={(e) => setBody(e.target.value)} placeholder="Écrire un message…" disabled={!selected} /><button className="primary" disabled={!selected}>Envoyer</button></form></section></div></>;
}

function Notifications() {
  const [items, setItems] = useState<NotificationItem[]>([]); const [error, setError] = useState('');
  const reload = useCallback(() => api<NotificationItem[]>('/notifications').then(setItems).catch((e) => setError(e.message)), []);
  useEffect(() => { void reload(); const timer = window.setInterval(() => void reload(), 5000); return () => window.clearInterval(timer); }, [reload]);
  async function markRead(id: number) { await api(`/notifications/${id}/read`, { method: 'POST' }); await reload(); }
  async function readAll() { await api('/notifications/read-all', { method: 'POST' }); await reload(); }
  return <><div className="page-head"><h1>Notifications</h1><button onClick={() => void readAll()}>Tout marquer lu</button></div>{error && <div className="error">{error}</div>}
    <div className="notifications">{items.map((n) => <article className={`card notification ${n.read ? '' : 'unread'}`} key={n.id}><div><h3>{n.title || 'Notification'}</h3><p>{n.message}</p><small>{n.category || ''} · {fmt(n.createdAt)}</small></div>{!n.read && <button onClick={() => void markRead(n.id)}>Marquer lu</button>}</article>)}{items.length === 0 && <p className="muted">Aucune notification.</p>}</div></>;
}

type RoomFormData = { name: string; roomType: string; location: string; equipment: string; capacity: number; status: string };
const emptyRoomForm: RoomFormData = { name: '', roomType: 'MEETING_ROOM', location: '', equipment: '', capacity: 10, status: 'AVAILABLE' };
function roomFormFrom(room: Room): RoomFormData { return { name: room.name || '', roomType: room.roomType || 'MEETING_ROOM', location: room.location || '', equipment: room.equipment || '', capacity: room.capacity || 1, status: room.status || 'AVAILABLE' }; }

function RoomFields({ form, setForm }: { form: RoomFormData; setForm: (form: RoomFormData) => void }) {
  return <>
    <label>Nom<input placeholder="Nom" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} required minLength={2} /></label>
    <label>Type<select value={form.roomType} onChange={(e) => setForm({ ...form, roomType: e.target.value })}>{ROOM_TYPES.map((t) => <option key={t} value={t}>{t}</option>)}</select></label>
    <label>Lieu<input placeholder="Lieu" value={form.location} onChange={(e) => setForm({ ...form, location: e.target.value })} required minLength={2} /></label>
    <label>Équipement<input placeholder="Équipement" value={form.equipment} onChange={(e) => setForm({ ...form, equipment: e.target.value })} /></label>
    <label>Capacité<input type="number" min={1} max={1000} value={form.capacity} onChange={(e) => setForm({ ...form, capacity: Number(e.target.value) })} required /></label>
    <label>Statut<select value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value })}><option value="AVAILABLE">Disponible</option><option value="OUT_OF_SERVICE">Hors service</option></select></label>
  </>;
}

function OwnerRooms() {
  const [rooms, setRooms] = useState<Room[]>([]); const [error, setError] = useState(''); const [notice, setNotice] = useState('');
  const [form, setForm] = useState<RoomFormData>(emptyRoomForm);
  const [editing, setEditing] = useState<Room | null>(null); const [editForm, setEditForm] = useState<RoomFormData>(emptyRoomForm);
  const reload = useCallback(() => api<Room[]>('/owner/rooms').then(setRooms).catch((e) => setError(e.message)), []);
  useEffect(() => { void reload(); }, [reload]);
  async function create(event: React.FormEvent) { event.preventDefault(); setError(''); setNotice(''); try { await api('/owner/rooms', { method: 'POST', body: json(form) }); setForm(emptyRoomForm); setNotice('Salle ajoutée.'); await reload(); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }
  async function saveEdit(event: React.FormEvent) { event.preventDefault(); if (!editing) return; setError(''); setNotice(''); try { await api(`/owner/rooms/${editing.id}`, { method: 'PUT', body: json(editForm) }); setEditing(null); setNotice('Salle modifiée.'); await reload(); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }
  async function remove(id: number) { if (!confirm('Supprimer cette salle si aucune dépendance bloquante ?')) return; setError(''); try { await api(`/owner/rooms/${id}`, { method: 'DELETE' }); await reload(); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }
  async function toggle(room: Room) { try { await api(`/owner/rooms/${room.id}`, { method: 'PUT', body: json({ ...roomFormFrom(room), status: room.status === 'AVAILABLE' ? 'OUT_OF_SERVICE' : 'AVAILABLE' }) }); await reload(); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }
  function startEdit(room: Room) { setEditing(room); setEditForm(roomFormFrom(room)); setError(''); }
  return <><h1>Mes salles OWNER</h1>{error && <div className="error">{error}</div>}{notice && <div className="success">{notice}</div>}
    <form className="card room-form" onSubmit={create}><h2>Ajouter une salle</h2><RoomFields form={form} setForm={setForm} /><button className="primary">Ajouter</button></form>
    <div className="room-grid">{rooms.map((room) => <article className="card" key={room.id}><h3>{room.name}</h3><p>{room.location}</p><p>{room.equipment}</p><small>{room.roomType} · {room.capacity} places · {room.status}</small><div className="actions"><button onClick={() => startEdit(room)}>Modifier</button><button onClick={() => void toggle(room)}>{room.status === 'AVAILABLE' ? 'Mettre hors service' : 'Remettre disponible'}</button><button onClick={() => void remove(room.id)}>Supprimer</button></div></article>)}</div>
    {editing && <div className="modal-backdrop" onClick={() => setEditing(null)}><form className="card modal room-form" onClick={(e) => e.stopPropagation()} onSubmit={saveEdit}><h2>Modifier {editing.name}</h2><RoomFields form={editForm} setForm={setEditForm} /><div className="actions"><button type="button" onClick={() => setEditing(null)}>Annuler</button><button className="primary">Enregistrer</button></div></form></div>}</>;
}

function Requests() {
  const [bookings, setBookings] = useState<Booking[]>([]); const [error, setError] = useState('');
  const reload = useCallback(() => api<Booking[]>('/owner/requests').then(setBookings).catch((e) => setError(e.message)), []);
  useEffect(() => { void reload(); const t = window.setInterval(() => void reload(), 5000); return () => window.clearInterval(t); }, [reload]);
  async function decide(id: number, action: 'accept' | 'refuse') { try { await api(`/owner/requests/${id}/${action}`, { method: 'POST', body: json({ comment: '' }) }); await reload(); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }
  return <><h1>Demandes</h1>{error && <div className="error">{error}</div>}<BookingTable bookings={bookings} actions={(b) => <><button onClick={() => void decide(b.id, 'accept')}>Accepter</button><button onClick={() => void decide(b.id, 'refuse')}>Refuser</button></>} /></>;
}

function OwnerBookings() { const [bookings, setBookings] = useState<Booking[]>([]); const [error, setError] = useState(''); useEffect(() => { api<Booking[]>('/owner/bookings').then(setBookings).catch((e) => setError(e.message)); }, []); return <><h1>Réservations de mes salles</h1>{error && <div className="error">{error}</div>}<BookingTable bookings={bookings} /></>; }

function AdminUsers() {
  const [users, setUsers] = useState<UserView[]>([]); const [error, setError] = useState('');
  const reload = useCallback(() => api<UserView[]>('/admin/users').then(setUsers).catch((e) => setError(e.message)), []);
  useEffect(() => { void reload(); }, [reload]);
  async function patch(id: number, body: unknown) { try { await api(`/admin/users/${id}`, { method: 'PUT', body: json(body) }); await reload(); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }
  async function remove(id: number) { if (!confirm('Supprimer cet utilisateur ?')) return; try { await api(`/admin/users/${id}`, { method: 'DELETE' }); await reload(); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }
  async function role(id: number, user: UserView, role: Role) { await patch(id, { firstName: user.firstName, lastName: user.lastName, email: user.email, phone: user.phone, role }); }
  async function status(id: number, status: string) { try { await api(`/admin/users/${id}/status`, { method: 'PATCH', body: json({ status }) }); await reload(); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }
  return <><h1>Gestion des utilisateurs</h1>{error && <div className="error">{error}</div>}<div className="table-wrap"><table><thead><tr><th>Nom</th><th>E-mail</th><th>Rôle</th><th>Statut</th><th>Actions</th></tr></thead><tbody>{users.map((u) => <tr key={u.id}><td>{nameOf(u)}</td><td>{u.email}</td><td><select value={u.role} onChange={(e) => void role(u.id, u, e.target.value as Role)}><option>USER</option><option>OWNER</option><option>ADMIN</option></select></td><td>{u.status}</td><td className="actions"><button onClick={() => void status(u.id, u.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE')}>Activer / suspendre</button><button onClick={() => void remove(u.id)}>Supprimer</button></td></tr>)}</tbody></table></div></>;
}

function AdminRooms() {
  const [rooms, setRooms] = useState<Room[]>([]); const [error, setError] = useState(''); const [notice, setNotice] = useState('');
  const [form, setForm] = useState<RoomFormData>(emptyRoomForm);
  const [editing, setEditing] = useState<Room | null>(null); const [editForm, setEditForm] = useState<RoomFormData>(emptyRoomForm);
  const reload = useCallback(() => api<Room[]>('/admin/rooms').then(setRooms).catch((e) => setError(e.message)), []);
  useEffect(() => { void reload(); }, [reload]);
  async function create(event: React.FormEvent) { event.preventDefault(); setError(''); try { await api('/admin/rooms', { method: 'POST', body: json(form) }); setForm(emptyRoomForm); setNotice('Salle créée.'); await reload(); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }
  async function saveEdit(event: React.FormEvent) { event.preventDefault(); if (!editing) return; setError(''); try { await api(`/admin/rooms/${editing.id}`, { method: 'PUT', body: json(editForm) }); setEditing(null); setNotice('Salle modifiée.'); await reload(); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }
  async function remove(id: number) { if (!confirm('Supprimer cette salle ? Si elle a un historique, le serveur refusera.')) return; try { await api(`/admin/rooms/${id}`, { method: 'DELETE' }); await reload(); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }
  function startEdit(room: Room) { setEditing(room); setEditForm(roomFormFrom(room)); }
  return <><h1>Salles (ADMIN)</h1>{error && <div className="error">{error}</div>}{notice && <div className="success">{notice}</div>}
    <form className="card room-form" onSubmit={create}><h2>Ajouter une salle</h2><RoomFields form={form} setForm={setForm} /><button className="primary">Ajouter</button></form>
    <div className="table-wrap"><table><thead><tr><th>Salle</th><th>Propriétaire</th><th>Type</th><th>Lieu</th><th>Capacité</th><th>Statut</th><th>Actions</th></tr></thead><tbody>{rooms.map((r) => <tr key={r.id}><td>{r.name}</td><td>{r.ownerName || r.ownerId || '—'}</td><td>{r.roomType}</td><td>{r.location}</td><td>{r.capacity}</td><td>{r.status}</td><td className="actions"><button onClick={() => startEdit(r)}>Modifier</button><button onClick={() => void remove(r.id)}>Supprimer</button></td></tr>)}</tbody></table></div>
    {editing && <div className="modal-backdrop" onClick={() => setEditing(null)}><form className="card modal room-form" onClick={(e) => e.stopPropagation()} onSubmit={saveEdit}><h2>Modifier {editing.name}</h2><RoomFields form={editForm} setForm={setEditForm} /><div className="actions"><button type="button" onClick={() => setEditing(null)}>Annuler</button><button className="primary">Enregistrer</button></div></form></div>}</>;
}

function AdminBookings() {
  const [bookings, setBookings] = useState<Booking[]>([]); const [error, setError] = useState('');
  const reload = () => api<Booking[]>('/admin/bookings').then(setBookings).catch((e) => setError(e.message)); useEffect(() => { void reload(); }, []);
  async function status(id: number, status: string) { try { await api(`/admin/bookings/${id}/status`, { method: 'PATCH', body: json({ status, comment: '' }) }); await reload(); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }
  return <><h1>Réservations (admin)</h1>{error && <div className="error">{error}</div>}<BookingTable bookings={bookings} actions={(b) => <><button onClick={() => void status(b.id, 'ACCEPTED')}>Accepter</button><button onClick={() => void status(b.id, 'REFUSED')}>Refuser</button><button onClick={() => void status(b.id, 'CANCELLED')}>Annuler</button></>} /></>;
}

function AdminAudit() { const [notifications, setNotifications] = useState<NotificationItem[]>([]); useEffect(() => { api<NotificationItem[]>('/notifications').then(setNotifications).catch(() => undefined); }, []); return <><h1>Journal d'audit</h1><p className="muted">Notifications persistées réelles ; journal immuable complet non implémenté.</p><NotificationsList items={notifications} /></>; }
function NotificationsList({ items }: { items: NotificationItem[] }) { return <div className="notifications">{items.map((n) => <article className="card" key={n.id}><strong>{n.title}</strong><p>{n.message}</p><small>{fmt(n.createdAt)}</small></article>)}</div>; }

function Profile({ user }: { user: UserView }) { return <><h1>Profil</h1><section className="card profile"><h2>{nameOf(user)}</h2><p>{user.email}</p><p>Rôle : <strong>{ROLE_LABELS[user.role] || user.role}</strong></p><p>Téléphone : {user.phone || '—'}</p><p>Statut : {user.status || '—'}</p><p>Lecture seule : aucun endpoint de mise à jour profil n'est exposé.</p></section></>; }
function Settings({ theme, setTheme }: { theme: 'light' | 'dark'; setTheme: (v: 'light' | 'dark') => void }) { return <><h1>Paramètres</h1><section className="card"><h2>Apparence</h2><button onClick={() => setTheme(theme === 'light' ? 'dark' : 'light')}>Thème {theme === 'light' ? 'clair' : 'sombre'}</button></section><section className="card"><h2>Temps réel</h2><p className="muted">Le chat utilise JMS temps réel + rafraîchissement web périodique ; websocket natif non implémenté.</p></section><section className="card"><h2>API</h2><code>{import.meta.env.VITE_MASALLE_API_URL || '/api (reverse proxy/Vite)'}</code></section></>; }

export default function App() {
  const [user, setUser] = useState<UserView | null>(null); const [checking, setChecking] = useState(true);
  const [page, setPage] = useState<Page>('dashboard'); const [theme, setTheme] = useState<'light' | 'dark'>('light'); const [unread, setUnread] = useState(0);
  const role = user?.role || 'USER';

  useEffect(() => { document.documentElement.dataset.theme = theme; }, [theme]);
  useEffect(() => {
    let cancelled = false;
    async function restore() { try { const me = await api<UserView>('/auth/me'); if (!cancelled) setUser(me); } catch { /* pas connecté */ } finally { if (!cancelled) setChecking(false); } }
    void restore(); return () => { cancelled = true; };
  }, []);
  useEffect(() => { if (!user) return; const timer = window.setInterval(() => { api<{ unreadCount: number }>('/notifications/unread-count').then((r) => setUnread(r.unreadCount)).catch(() => undefined); api<{ unreadCount: number }>('/chat/unread-count').then((r) => setUnread((n) => n + r.unreadCount)).catch(() => undefined); }, 5000); return () => window.clearInterval(timer); }, [user]);

  function login(me: UserView, token: string) { localStorage.setItem('masalle.web.token', token); setUser(me); setPage('dashboard'); }
  async function logout() { try { await api('/auth/logout', { method: 'POST' }); } catch { /* serveur déjà arrêté */ } localStorage.removeItem('masalle.web.token'); setUser(null); }

  const nav: { id: Page; label: string }[] = [
    { id: 'dashboard', label: 'Dashboard' }, { id: 'rooms', label: 'Salles' }, { id: 'bookings', label: 'Réservations' }, { id: 'calendar', label: 'Calendrier' }, { id: 'chat', label: 'Chat' }, { id: 'notifications', label: 'Notifications' },
    ...(role === 'OWNER' ? [{ id: 'ownerRooms' as Page, label: 'Mes salles' }, { id: 'ownerRequests' as Page, label: 'Demandes' }, { id: 'ownerBookings' as Page, label: 'Salles réservées' }] : []),
    ...(role === 'ADMIN' ? [{ id: 'adminUsers' as Page, label: 'Utilisateurs' }, { id: 'adminRooms' as Page, label: 'Salles admin' }, { id: 'adminBookings' as Page, label: 'Réservations admin' }, { id: 'adminAudit' as Page, label: 'Journal' }] : []),
    { id: 'profile', label: 'Profil' }, { id: 'settings', label: 'Paramètres' },
  ];

  let content: React.ReactNode;
  if (page === 'dashboard') content = user && <Dashboard user={user} role={role} />;
  else if (page === 'rooms') content = user ? <Catalogue user={user} /> : null;
  else if (page === 'bookings') content = <MyBookings />;
  else if (page === 'calendar') content = <CalendarPage role={role} />;
  else if (page === 'chat') content = user ? <Chat user={user} /> : null;
  else if (page === 'notifications') content = <Notifications />;
  else if (page === 'profile') content = user ? <Profile user={user} /> : null;
  else if (page === 'settings') content = <Settings theme={theme} setTheme={setTheme} />;
  else if (page === 'ownerRooms') content = <OwnerRooms />;
  else if (page === 'ownerRequests') content = <Requests />;
  else if (page === 'ownerBookings') content = <OwnerBookings />;
  else if (page === 'adminUsers') content = <AdminUsers />;
  else if (page === 'adminRooms') content = <AdminRooms />;
  else if (page === 'adminBookings') content = <AdminBookings />;
  else if (page === 'adminAudit') content = <AdminAudit />;

  if (checking) return <div className="loading">Chargement…</div>;
  if (!user) return <Login onLogin={login} />;

  return <div className="app-shell"><aside className="sidebar"><div className="brand"><span className="logo">M</span><strong>MaSalle</strong></div><nav>{nav.map((item) => <button key={item.id} className={page === item.id ? 'active' : ''} onClick={() => setPage(item.id)}>{item.label}{item.id === 'notifications' && unread > 0 ? <b>{unread}</b> : null}</button>)}</nav><button className="logout" onClick={() => void logout()}>Déconnexion</button></aside><main className="main"><header className="topbar"><span>MaSalle · {ROLE_LABELS[role]}</span><span>{user.email}</span></header><div className="content">{content}</div></main></div>;
}
