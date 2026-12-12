package voice.media.config

import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import voice.media.storage.ObjectStorage

@Configuration(proxyBeanMethods = false)
@Import(ObjectStorage::class)
class ObjectStorageConfiguration
