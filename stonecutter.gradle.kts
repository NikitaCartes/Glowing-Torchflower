plugins {
    id("dev.kikugie.stonecutter")
    id("me.modmuss50.mod-publish-plugin") version "2.2.0"
}

stonecutter active "26.2-fabric"

stonecutter parameters {
    val loader = current.project.substringAfterLast('-')
    constants.match(loader, "fabric", "neoforge", "forge")

    // Forge 1.20.1 shares the loader-agnostic code with different loader packages.
    replacements.string(loader == "forge") {
        replace("net.neoforged.fml.loading.FMLPaths", "net.minecraftforge.fml.loading.FMLPaths")
    }
}

stonecutter.tasks {
    order("publishMods")
}

tasks.register<Delete>("cleanCollectedJars") {
    delete(layout.buildDirectory.dir("libs"))
}

publishMods {
    val githubToken = System.getenv("GITHUB_TOKEN") ?: ""
    val modVersion = findProperty("mod_version")?.toString()
        ?: file("stonecutter.properties.toml").readLines()
            .first { it.trim().startsWith("mod_version") }
            .substringAfter('=').trim().trim('"')

    dryRun = githubToken.isEmpty()
    version = modVersion
    displayName = modVersion
    changelog = rootProject.file("RELEASE_NOTE.md").readText()
    type = STABLE

    github {
        accessToken = githubToken
        repository = "NikitaCartes/Glowing-Torchflower"
        commitish = "stonecutter"
        tagName = modVersion
        allowEmptyFiles = true
    }
}
