package voice.notifications.api

interface NotificationSender {
    fun send(subject: String, message: String, target: String)
}
