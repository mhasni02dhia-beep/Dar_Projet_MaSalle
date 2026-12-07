package com.masalle.server.service;

import com.masalle.model.Notification;
import com.masalle.model.NotificationCategory;
import com.masalle.model.Role;
import com.masalle.model.User;
import com.masalle.server.dao.NotificationDao;
import com.masalle.server.dao.UserDao;
import com.masalle.server.service.exception.NotFoundException;
import com.masalle.util.DateTimeUtil;

import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Notifications persistees : creation, lecture, compteur et marquage lu.
 *
 * Une notification ne doit jamais faire echouer une operation metier deja
 * validee : les erreurs sont journalisees et non propagees.
 */
public class NotificationService {
    private static final Logger LOGGER = Logger.getLogger(NotificationService.class.getName());

    private final NotificationDao notificationDao;
    private final UserDao userDao;

    public NotificationService(NotificationDao notificationDao, UserDao userDao) {
        this.notificationDao = notificationDao;
        this.userDao = userDao;
    }

    public void notifyUser(long userId, String title, String message,
                           NotificationCategory category, Long bookingId, Long roomId) {
        if (userId <= 0) {
            return;
        }
        try {
            Notification notification = new Notification();
            notification.setUserId(userId);
            notification.setTitle(title);
            notification.setMessage(message);
            notification.setCategory(category);
            notification.setBookingId(bookingId);
            notification.setRoomId(roomId);
            notification.setRead(false);
            notification.setCreatedAt(DateTimeUtil.now());
            notificationDao.insert(notification);
        } catch (RuntimeException ex) {
            LOGGER.log(Level.WARNING, "Notification persistee impossible pour l'utilisateur " + userId, ex);
        }
    }

    public void notifyAdmins(String title, String message, NotificationCategory category,
                             Long bookingId, Long roomId) {
        try {
            List<User> admins = userDao.findByRole(Role.ADMIN);
            for (User admin : admins) {
                notifyUser(admin.getId(), title, message, category, bookingId, roomId);
            }
        } catch (RuntimeException ex) {
            LOGGER.log(Level.WARNING, "Notification des administrateurs impossible", ex);
        }
    }

    public List<Notification> listForUser(long userId) {
        return notificationDao.findByUser(userId, 200);
    }

    public long unreadCount(long userId) {
        return notificationDao.countUnread(userId);
    }

    public void markRead(long userId, long notificationId) {
        if (!notificationDao.markRead(notificationId, userId)) {
            throw new NotFoundException("Notification introuvable : id=" + notificationId);
        }
    }

    public int markAllRead(long userId) {
        return notificationDao.markAllRead(userId);
    }

    public long unreadCountAll() {
        return notificationDao.countUnreadAll();
    }
}
