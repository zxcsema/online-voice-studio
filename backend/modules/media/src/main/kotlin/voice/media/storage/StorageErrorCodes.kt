package voice.media.storage

internal object StorageErrorCodes {
    const val BUCKET_ALREADY_OWNED = "BucketAlreadyOwnedByYou"
    const val STORAGE_FULL = "XMinioStorageFull"
    val missingObject = setOf("NoSuchKey", "NoSuchBucket", "NotFound")
}
