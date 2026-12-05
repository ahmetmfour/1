package com.ahmetm4.hyperislandpro

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class IslandNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Bildirim erişimi medya oturumlarını okuyabilmek için de kullanılır.
        // Sonraki aşamada uygulama bazlı bildirim kartları ve hızlı yanıt eklenecek.
    }
}
