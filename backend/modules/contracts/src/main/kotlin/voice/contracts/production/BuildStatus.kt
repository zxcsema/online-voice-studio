package voice.contracts.production

enum class BuildStatus(val terminal: Boolean = false) {
    ACCEPTED,
    QUEUED,
    PROCESSING,
    READY(terminal = true),
    FAILED(terminal = true),
    CANCELLED(terminal = true),
}
