package voice.media.api

class StorageFullException(cause: Throwable) :
    RuntimeException("В медиахранилище закончился резерв свободного места", cause)
