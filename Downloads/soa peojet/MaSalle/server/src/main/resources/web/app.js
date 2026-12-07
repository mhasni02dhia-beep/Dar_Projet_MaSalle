/* MaSalle - Interface web
 * Appelle l'API REST (/api). Les regles metier restent cote serveur (partagees avec SOAP).
 */
const API = '/api';

const state = {
  rooms: [],
  bookings: [],
  health: null,
  activeView: 'dashboard'
};

const ROOM_TYPES = {
  AMPHITHEATER: 'Amphithéâtre',
  CLASSROOM: 'Salle de cours',
  MEETING_ROOM: 'Salle de réunion',
  LAB: 'Laboratoire',
  CONFERENCE_ROOM: 'Salle de conférence'
};
const ROOM_STATUS = { AVAILABLE: 'Disponible', OUT_OF_SERVICE: 'Hors service' };
const BOOKING_STATUS = { CONFIRMED: 'Confirmée', CANCELLED: 'Annulée' };

function $(id) { return document.getElementById(id); }

function escapeHtml(value) {
  return String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function fmtDateTime(value) {
  if (!value) return '-';
  // expected 2026-12-10T09:00:00 or 2026-12-10T09:00
  const v = String(value).replace('T', ' ');
  return v.length >= 16 ? v.slice(0, 16) : v;
}

function badge(text, kind) {
  return `<span class="badge ${kind}">${escapeHtml(text)}</span>`;
}

function roomStatusBadge(status) {
  return status === 'AVAILABLE' ? badge('Disponible', 'badge-ok') : badge('Hors service', 'badge-warn');
}
function bookingStatusBadge(status) {
  return status === 'CONFIRMED' ? badge('Confirmée', 'badge-ok') : badge('Annulée', 'badge-muted');
}

function showToast(message, type = 'info') {
  const el = $('toast');
  el.className = `toast toast-${type}`;
  el.textContent = message;
  clearTimeout(showToast._timer);
  showToast._timer = setTimeout(() => el.classList.add('hidden'), 4200);
}
function hideToast() { $('toast').classList.add('hidden'); }

async function api(path, options = {}) {
  const res = await fetch(API + path, {
    headers: { 'Accept': 'application/json', ...(options.body ? { 'Content-Type': 'application/json' } : {}), ...(options.headers || {}) },
    ...options
  });
  const text = await res.text();
  let data = null;
  if (text) {
    try { data = JSON.parse(text); } catch { data = text; }
  }
  if (!res.ok) {
    const msg = (data && typeof data === 'object' && (data.message || data.error)) || `Erreur HTTP ${res.status}`;
    const err = new Error(msg);
    err.status = res.status;
    err.data = data;
    throw err;
  }
  return data;
}

async function loadHealth() {
  try {
    const health = await api('/health');
    state.health = health;
    $('restStatus').textContent = 'REST : opérationnel';
    $('restDot').className = 'dot dot-ok';
    $('restBadge').className = 'badge badge-ok';
    $('restBadge').textContent = 'UP';
    $('dbBadge').className = 'badge badge-ok';
    $('dbBadge').textContent = 'OK';
    $('dbLabel').textContent = health.database || 'SQLite';
    $('restUrlLabel').textContent = window.location.origin + '/api';
    $('soapUrlLabel').textContent = window.location.origin.replace(':8080', ':8081') + '/ws/reservation';
    $('footerMeta').textContent = `API : ${window.location.origin}/api  |  ${fmtDateTime(health.time)}`;
  } catch (e) {
    $('restStatus').textContent = 'REST : indisponible';
    $('restDot').className = 'dot dot-bad';
    $('restBadge').className = 'badge badge-bad';
    $('restBadge').textContent = 'DOWN';
    $('dbBadge').className = 'badge badge-bad';
    $('dbBadge').textContent = 'Erreur';
    $('dbLabel').textContent = e.message;
  }
  // SOAP: simple indication (WSDL sur port 8081) - on ne peut pas appeler SOAP facilement en JS
  $('soapStatus').textContent = 'SOAP : disponible (WSDL 8081)';
  $('soapDot').className = 'dot dot-ok';
  $('soapBadge').className = 'badge badge-ok';
  $('soapBadge').textContent = 'WSDL';
}

async function loadRooms() {
  state.rooms = await api('/rooms');
  renderRooms();
  fillBookingRoomSelect();
}
async function loadBookings() {
  state.bookings = await api('/bookings');
  renderBookings();
  renderRecentBookings();
}

function renderStats() {
  const rooms = state.rooms;
  const bookings = state.bookings;
  const confirmed = bookings.filter(b => b.status === 'CONFIRMED');
  const cancelled = bookings.filter(b => b.status === 'CANCELLED');
  const now = new Date();
  const upcoming = confirmed.filter(b => {
    const d = new Date(String(b.startDateTime));
    return !isNaN(d) && d >= new Date(now.getFullYear(), now.getMonth(), now.getDate());
  });
  $('statRooms').textContent = rooms.length;
  const available = rooms.filter(r => r.status === 'AVAILABLE').length;
  $('statRoomsHint').textContent = `${available} disponible(s)`;
  $('statConfirmed').textContent = confirmed.length;
  $('statConfirmedHint').textContent = confirmed.length > 1 ? 'Créneaux actifs' : 'Créneau actif';
  $('statCancelled').textContent = cancelled.length;
  $('statUpcoming').textContent = upcoming.length;
  $('statUpcomingHint').textContent = upcoming.length > 0 ? 'À venir / en cours' : 'Aucun créneau à venir';
}

function renderRecentBookings() {
  const body = $('recentBookingsBody');
  const items = [...state.bookings].sort((a, b) => (b.id || 0) - (a.id || 0)).slice(0, 5);
  if (items.length === 0) {
    body.innerHTML = '<tr><td colspan="4" class="empty">Aucune réservation pour le moment.</td></tr>';
    return;
  }
  body.innerHTML = items.map(b => `
    <tr>
      <td>${escapeHtml(b.roomName || ('Salle #' + b.roomId))}</td>
      <td>${escapeHtml(b.title)}</td>
      <td>${escapeHtml(fmtDateTime(b.startDateTime))}</td>
      <td>${bookingStatusBadge(b.status)}</td>
    </tr>`).join('');
}

function renderRooms() {
  const q = ($('roomSearch').value || '').trim().toLowerCase();
  const body = $('roomsBody');
  const items = state.rooms.filter(r => {
    if (!q) return true;
    const hay = [r.name, r.roomType, ROOM_TYPES[r.roomType], r.location, r.equipment, r.status].join(' ').toLowerCase();
    return hay.includes(q);
  });
  if (items.length === 0) {
    body.innerHTML = '<tr><td colspan="6" class="empty">Aucune salle trouvée.</td></tr>';
    return;
  }
  body.innerHTML = items.map(r => `
    <tr>
      <td><strong>${escapeHtml(r.name)}</strong></td>
      <td>${escapeHtml(ROOM_TYPES[r.roomType] || r.roomType || '-')}</td>
      <td>${escapeHtml(r.location || '-')}</td>
      <td>${escapeHtml(String(r.capacity ?? '-'))}</td>
      <td>${roomStatusBadge(r.status)}</td>
      <td>
        <div class="actions">
          <button class="btn btn-secondary btn-sm" onclick="editRoom(${r.id})">Modifier</button>
          <button class="btn btn-danger btn-sm" onclick="deleteRoom(${r.id}, '${escapeHtml(r.name).replace(/'/g, "\\'")}')">Supprimer</button>
        </div>
      </td>
    </tr>`).join('');
}

function renderBookings() {
  const filter = $('bookingFilter').value;
  const body = $('bookingsBody');
  let items = [...state.bookings].sort((a, b) => (b.id || 0) - (a.id || 0));
  if (filter !== 'ALL') items = items.filter(b => b.status === filter);
  if (items.length === 0) {
    body.innerHTML = '<tr><td colspan="8" class="empty">Aucune réservation.</td></tr>';
    return;
  }
  body.innerHTML = items.map(b => `
    <tr>
      <td><strong>${escapeHtml(b.roomName || ('Salle #' + b.roomId))}</strong></td>
      <td>${escapeHtml(b.title)}</td>
      <td>${escapeHtml(b.organizer)}</td>
      <td>${escapeHtml(fmtDateTime(b.startDateTime))}</td>
      <td>${escapeHtml(fmtDateTime(b.endDateTime))}</td>
      <td>${escapeHtml(String(b.participants ?? '-'))}</td>
      <td>${bookingStatusBadge(b.status)}</td>
      <td>
        <div class="actions">
          ${b.status === 'CONFIRMED'
            ? `<button class="btn btn-danger btn-sm" onclick="cancelBooking(${b.id})">Annuler</button>`
            : `<span class="muted">Historique</span>`}
        </div>
      </td>
    </tr>`).join('');
}

/* Navigation */
function showView(name) {
  state.activeView = name;
  document.querySelectorAll('.view').forEach(v => v.classList.add('hidden'));
  $('view-' + name).classList.remove('hidden');
  document.querySelectorAll('.nav-btn').forEach(btn => {
    btn.classList.toggle('active', btn.dataset.view === name);
  });
  const titles = {
    dashboard: ['Tableau de bord', "Vue d'ensemble de MaSalle."],
    rooms: ['Salles', 'Gérez les salles disponibles sur le campus.'],
    bookings: ['Réservations', 'Créez et suivez les réservations de salles.']
  };
  const t = titles[name] || titles.dashboard;
  $('pageTitle').textContent = t[0];
  $('pageSubtitle').textContent = t[1];
  if (name === 'rooms') renderRooms();
  if (name === 'bookings') renderBookings();
}

/* Room modal */
function openRoomModal(room = null) {
  $('roomModalTitle').textContent = room ? 'Modifier la salle' : 'Nouvelle salle';
  $('roomId').value = room ? room.id : '';
  $('roomName').value = room ? (room.name || '') : '';
  $('roomType').value = room ? (room.roomType || 'MEETING_ROOM') : 'MEETING_ROOM';
  $('roomCapacity').value = room ? (room.capacity ?? 20) : 20;
  $('roomLocation').value = room ? (room.location || '') : '';
  $('roomEquipment').value = room ? (room.equipment || '') : '';
  $('roomStatus').value = room ? (room.status || 'AVAILABLE') : 'AVAILABLE';
  $('roomFormError').classList.add('hidden');
  $('roomModal').classList.remove('hidden');
}
function closeRoomModal() { $('roomModal').classList.add('hidden'); }

function editRoom(id) {
  const room = state.rooms.find(r => r.id === id);
  if (room) openRoomModal(room);
}

async function saveRoom(event) {
  event.preventDefault();
  const id = $('roomId').value;
  const payload = {
    name: $('roomName').value.trim(),
    roomType: $('roomType').value,
    capacity: Number($('roomCapacity').value),
    location: $('roomLocation').value.trim(),
    equipment: $('roomEquipment').value.trim(),
    status: $('roomStatus').value
  };
  const err = $('roomFormError');
  err.classList.add('hidden');
  $('roomSaveBtn').disabled = true;
  try {
    if (id) {
      await api(`/rooms/${id}`, { method: 'PUT', body: JSON.stringify(payload) });
      showToast('Salle mise à jour.', 'success');
    } else {
      await api('/rooms', { method: 'POST', body: JSON.stringify(payload) });
      showToast('Salle créée.', 'success');
    }
    closeRoomModal();
    await refreshAll();
  } catch (e) {
    err.textContent = e.message;
    err.classList.remove('hidden');
  } finally {
    $('roomSaveBtn').disabled = false;
  }
}

async function deleteRoom(id, name) {
  if (!confirm(`Supprimer la salle « ${name} » ?\nCette action est refusée si la salle a un historique de réservations.`)) return;
  try {
    await api(`/rooms/${id}`, { method: 'DELETE' });
    showToast('Salle supprimée.', 'success');
    await refreshAll();
  } catch (e) {
    showToast(e.message, 'error');
  }
}

/* Booking modal */
function fillBookingRoomSelect() {
  const select = $('bookingRoom');
  const rooms = state.rooms.filter(r => r.status === 'AVAILABLE');
  const previous = select.value;
  if (rooms.length === 0) {
    select.innerHTML = '<option value="">Aucune salle disponible</option>';
    return;
  }
  select.innerHTML = rooms.map(r => `<option value="${r.id}">${escapeHtml(r.name)} (${escapeHtml(ROOM_TYPES[r.roomType] || r.roomType)}, ${r.capacity} places)</option>`).join('');
  if (previous && rooms.some(r => String(r.id) === String(previous))) select.value = previous;
}

function defaultBookingDateTime() {
  const d = new Date();
  d.setDate(d.getDate() + 1);
  d.setMinutes(0, 0, 0);
  const pad = n => String(n).padStart(2, '0');
  const date = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  const start = `${pad(Math.max(9, d.getHours()))}:00`;
  const endHour = Math.min(23, Math.max(9, d.getHours()) + 1);
  const end = `${pad(endHour)}:00`;
  return { date, start, end: endHour > Math.max(9, d.getHours()) ? end : '10:00' };
}

function openBookingModal() {
  fillBookingRoomSelect();
  const def = defaultBookingDateTime();
  $('bookingDate').value = def.date;
  $('bookingStart').value = def.start;
  $('bookingEnd').value = def.end;
  $('bookingTitle').value = '';
  $('bookingOrganizer').value = '';
  $('bookingParticipants').value = 10;
  $('bookingFormError').classList.add('hidden');
  $('bookingModal').classList.remove('hidden');
}
function closeBookingModal() { $('bookingModal').classList.add('hidden'); }

async function saveBooking(event) {
  event.preventDefault();
  const err = $('bookingFormError');
  err.classList.add('hidden');
  const date = $('bookingDate').value;
  const start = $('bookingStart').value;
  const end = $('bookingEnd').value;
  if (!date || !start || !end) {
    err.textContent = 'Date et heures obligatoires.';
    err.classList.remove('hidden');
    return;
  }
  const payload = {
    roomId: Number($('bookingRoom').value),
    title: $('bookingTitle').value.trim(),
    organizer: $('bookingOrganizer').value.trim(),
    participants: Number($('bookingParticipants').value),
    startDateTime: `${date}T${start}:00`,
    endDateTime: `${date}T${end}:00`
  };
  $('bookingSaveBtn').disabled = true;
  try {
    await api('/bookings', { method: 'POST', body: JSON.stringify(payload) });
    showToast('Réservation créée.', 'success');
    closeBookingModal();
    await refreshAll();
  } catch (e) {
    err.textContent = e.message;
    err.classList.remove('hidden');
  } finally {
    $('bookingSaveBtn').disabled = false;
  }
}

async function cancelBooking(id) {
  if (!confirm(`Annuler la réservation #${id} ?\nL'historique sera conservé.`)) return;
  try {
    await api(`/bookings/${id}`, { method: 'DELETE' });
    showToast('Réservation annulée (historique conservé).', 'success');
    await refreshAll();
  } catch (e) {
    showToast(e.message, 'error');
  }
}

async function refreshAll() {
  hideToast();
  try {
    await loadHealth();
    await Promise.all([loadRooms(), loadBookings()]);
    renderStats();
  } catch (e) {
    showToast('Chargement impossible : ' + e.message + '. Vérifiez que le serveur est démarré.', 'error');
  }
}

function wire() {
  document.querySelectorAll('.nav-btn').forEach(btn => {
    btn.addEventListener('click', () => showView(btn.dataset.view));
  });
  $('refreshBtn').addEventListener('click', refreshAll);
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') { closeRoomModal(); closeBookingModal(); }
  });
}

window.showView = showView;
window.openRoomModal = openRoomModal;
window.closeRoomModal = closeRoomModal;
window.editRoom = editRoom;
window.saveRoom = saveRoom;
window.deleteRoom = deleteRoom;
window.openBookingModal = openBookingModal;
window.closeBookingModal = closeBookingModal;
window.saveBooking = saveBooking;
window.cancelBooking = cancelBooking;

wire();
refreshAll();
