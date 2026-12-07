export type Role = 'USER' | 'OWNER' | 'ADMIN';
export type BookingStatus = 'PENDING' | 'ACCEPTED' | 'REFUSED' | 'CONFIRMED' | 'CANCELLED';

export interface UserView {
  id: number;
  firstName?: string;
  lastName?: string;
  fullName?: string;
  email: string;
  phone?: string;
  role: Role;
  status?: string;
}

export interface Room {
  id: number;
  name: string;
  roomType?: string;
  location?: string;
  equipment?: string;
  status?: string;
  capacity?: number;
  ownerId?: number;
  ownerName?: string;
}

export interface Booking {
  id: number;
  roomId?: number;
  roomName?: string;
  title?: string;
  organizer?: string;
  participants?: number;
  startDateTime?: string;
  endDateTime?: string;
  status?: BookingStatus | string;
  userId?: number;
  requesterName?: string;
  createdAt?: string;
  cancelledAt?: string;
  decidedAt?: string;
  decisionComment?: string;
}

export interface Conversation {
  id: number;
  type: string;
  bookingId?: number | null;
  createdAt?: string;
  lastMessageAt?: string | null;
  unreadCount: number;
  lastMessagePreview?: string | null;
}

export interface ChatMessage {
  id?: number;
  conversationId: number;
  senderId: number;
  senderName?: string;
  recipientId?: number | null;
  body: string;
  sentAt?: string;
  readAt?: string | null;
  bookingId?: number | null;
}

export interface NotificationItem {
  id: number;
  title?: string;
  message?: string;
  category?: string;
  bookingId?: number;
  roomId?: number;
  read?: boolean;
  createdAt?: string;
}

export interface StatsResponse {
  totalUsers?: number;
  users?: number;
  owners?: number;
  admins?: number;
  totalRooms?: number;
  availableRooms?: number;
  totalBookings?: number;
  pendingRequests?: number;
  acceptedBookings?: number;
  refusedBookings?: number;
  confirmedBookings?: number;
  cancelledBookings?: number;
  unreadNotifications?: number;
}
