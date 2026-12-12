package voice.media.storage

import io.minio.*
import io.minio.errors.ErrorResponseException
import io.minio.http.Method
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpHeaders
import voice.media.api.LiveStorage
import voice.media.api.MediaContentTypes
import voice.media.api.ObjectStore
import voice.media.api.StorageFullException
import java.io.ByteArrayInputStream
import java.nio.file.Path
import java.util.concurrent.TimeUnit

private const val SIGNING_REGION = "us-east-1"
private const val SIGNED_LINK_TTL_MINUTES = 10
private const val SEGMENT_CACHE_TTL_SECONDS = 86_400
private const val SEGMENT_CACHE_CONTROL = "public, max-age=$SEGMENT_CACHE_TTL_SECONDS, immutable"
private const val PLAYLIST_CACHE_CONTROL = "no-store"

internal class ObjectStorage(
    @Value("\${storage.endpoint:http://minio:9000}") endpoint: String,
    @param:Value("\${storage.public-endpoint:http://localhost:9000}") private val publicEndpoint: String,
    @Value("\${storage.access-key:studio-media}") accessKey: String,
    @Value("\${storage.secret-key:studio-media-demo}") secretKey: String,
    @param:Value("\${storage.bucket:studio}") private val bucket: String,
    @param:Value("\${storage.live-bucket:live}") private val liveBucket: String,
) : ObjectStore, LiveStorage {
    private val client = MinioClient.builder().endpoint(endpoint).credentials(accessKey, secretKey).build()
    private val signer = MinioClient.builder().endpoint(publicEndpoint).credentials(accessKey, secretKey)
        .region(SIGNING_REGION).build()

    @Volatile
    private var initialized = false

    @Volatile
    private var liveInitialized = false

    @Synchronized
    private fun initialize() {
        if (initialized) return
        ensureBucket(bucket)
        initialized = true
    }

    @Synchronized
    private fun initializeLive() {
        if (liveInitialized) return
        require(liveBucket != bucket)
        ensureBucket(liveBucket)
        client.setBucketPolicy(
            SetBucketPolicyArgs.builder().bucket(liveBucket).config(
                """
                {"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":"*",
                "Action":["s3:GetObject"],"Resource":["arn:aws:s3:::$liveBucket/*"]}]}
                """.trimIndent(),
            ).build(),
        )
        liveInitialized = true
    }

    private fun ensureBucket(name: String) {
        if (client.bucketExists(BucketExistsArgs.builder().bucket(name).build())) return
        try {
            client.makeBucket(MakeBucketArgs.builder().bucket(name).build())
        } catch (error: ErrorResponseException) {
            if (error.errorResponse().code() != StorageErrorCodes.BUCKET_ALREADY_OWNED) throw error
        }
    }

    override fun publishSegment(source: String, destination: String) {
        initializeLive()
        client.copyObject(
            CopyObjectArgs.builder().bucket(liveBucket).`object`(destination)
                .source(CopySource.builder().bucket(bucket).`object`(source).build())
                .metadataDirective(Directive.REPLACE)
                .headers(
                    mapOf(
                        HttpHeaders.CONTENT_TYPE to MediaContentTypes.MPEG_TS,
                        HttpHeaders.CACHE_CONTROL to SEGMENT_CACHE_CONTROL,
                    ),
                )
                .build(),
        )
    }

    override fun publishPlaylist(key: String, playlist: String) {
        initializeLive()
        val bytes = playlist.toByteArray(Charsets.UTF_8)
        client.putObject(
            PutObjectArgs.builder().bucket(liveBucket).`object`(key)
                .stream(ByteArrayInputStream(bytes), bytes.size.toLong(), -1)
                .contentType(MediaContentTypes.HLS_PLAYLIST)
                .headers(mapOf(HttpHeaders.CACHE_CONTROL to PLAYLIST_CACHE_CONTROL))
                .build(),
        )
    }

    override fun liveUrl(key: String) = "${publicEndpoint.trimEnd('/')}/$liveBucket/$key"

    override fun store(key: String, path: Path, contentType: String) {
        try {
            initialize()
            client.uploadObject(
                UploadObjectArgs.builder().bucket(bucket).`object`(key)
                    .filename(path.toString()).contentType(contentType).build(),
            )
        } catch (error: ErrorResponseException) {
            if (error.errorResponse().code() == StorageErrorCodes.STORAGE_FULL) throw StorageFullException(error)
            throw error
        }
    }

    override fun remove(key: String) {
        client.removeObject(RemoveObjectArgs.builder().bucket(bucket).`object`(key).build())
    }

    override fun download(key: String, path: Path) {
        client.downloadObject(
            DownloadObjectArgs.builder().bucket(bucket).`object`(key)
                .filename(path.toString()).overwrite(true).build(),
        )
    }

    override fun size(key: String): Long? = try {
        client.statObject(StatObjectArgs.builder().bucket(bucket).`object`(key).build()).size()
    } catch (error: ErrorResponseException) {
        if (error.errorResponse().code() !in StorageErrorCodes.missingObject) throw error
        null
    }

    override fun browserUrl(key: String): String = signer.getPresignedObjectUrl(
        GetPresignedObjectUrlArgs.builder().bucket(bucket).`object`(key)
            .method(Method.GET).expiry(SIGNED_LINK_TTL_MINUTES, TimeUnit.MINUTES).build(),
    )

    override fun open(key: String, offset: Long, length: Long) = client.getObject(
        GetObjectArgs.builder().bucket(bucket).`object`(key).offset(offset).length(length).build(),
    )
}
