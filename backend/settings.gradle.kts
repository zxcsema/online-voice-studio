rootProject.name = "OnlineVoiceStudio"

val modules = listOf(
    "app", "contracts", "studio", "production",
    "media", "catalog", "contests", "identity", "notifications",
)

for (module in modules) {
    include(":$module")
    project(":$module").projectDir = file("modules/$module")
}

include(":media-worker")
project(":media-worker").projectDir = file("modules/media-worker")
