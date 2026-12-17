plugins {
    id("java")
    id("net.neoforged.moddev.legacyforge") version "2.0.147"
    id("com.gradleup.shadow") version "9.4.2"
    id("me.modmuss50.mod-publish-plugin") version "2.2.0"
}

// Enables [forge."1.20.1"] property lookup.
stonecutter {
    val (version, loader) = current.project.split('-', limit = 2)
    properties.tags(version, loader)
}

repositories {
    mavenCentral()
    maven("https://maven.minecraftforge.net/")
}

// The game's own Java, not the toolchain's.
val javaVersion = property("java_version").toString().toInt()

base.archivesName = "${property("mod_id")}-forge-mc${property("minecraft_version")}"
version = property("mod_version").toString()

java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(25)) }
    withSourcesJar()
}

legacyForge {
    version = "${property("minecraft_version")}-${property("forge_version")}"

    runs {
        create("server") {
            server()
            programArgument("--nogui")
            gameDirectory.set(file("run"))
        }
    }
    mods {
        create("glowingtorchflower") {
            sourceSet(sourceSets.main.get())
        }
    }
}

val shaded = configurations.create("shaded")
configurations {
    compileOnly { extendsFrom(shaded) }
    runtimeOnly { extendsFrom(shaded) }
    // Dev runs load the mod classes from the game module, so unrelocated libraries need the legacy classpath.
    named("serverAdditionalRuntimeClasspath") { extendsFrom(shaded) }
}

dependencies {
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")

    shaded("org.spongepowered:configurate-core:${property("hocon_version")}")
    shaded("org.spongepowered:configurate-hocon:${property("hocon_version")}")
    shaded("org.apache.commons:commons-text:${property("commons_text_version")}")
    shaded("com.typesafe:config:${property("typesafe_config_version")}")
    shaded("io.leangen.geantyref:geantyref:${property("geantyref_version")}")
}

mixin {
    add(sourceSets.main.get(), "glowing-torchflower.refmap.json")
    config("glowing-torchflower.mixins.json")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(javaVersion)
    dependsOn("stonecutterGenerate")
}

tasks.shadowJar {
    archiveClassifier.set("dev-shadow")
    configurations = listOf(shaded)
    mergeServiceFiles()

    relocate("org.spongepowered.configurate", "xyz.nikitacartes.glowingtorchflower.shadow.configurate")
    relocate("com.typesafe.config", "xyz.nikitacartes.glowingtorchflower.shadow.config")
    relocate("io.leangen.geantyref", "xyz.nikitacartes.glowingtorchflower.shadow.geantyref")
    relocate("net.kyori.option", "xyz.nikitacartes.glowingtorchflower.shadow.option")
    relocate("org.apache.commons.text", "xyz.nikitacartes.glowingtorchflower.shadow.commons.text")
    relocate("org.apache.commons.lang3", "xyz.nikitacartes.glowingtorchflower.shadow.commons.lang3")

    from(sourceSets.main.get().output)
}

val modExpansions = mapOf(
    "version" to project.version.toString(),
    "supported_minecraft_version" to property("supported_minecraft_version").toString(),
    "forge_version" to property("forge_version").toString(),
    "mod_id" to property("mod_id").toString(),
    "mod_name" to property("mod_name").toString(),
    "java_version" to javaVersion.toString()
)

tasks.processResources {
    exclude("META-INF/neoforge.mods.toml", "fabric.mod.json")

    inputs.properties(modExpansions)
    filesMatching("META-INF/mods.toml") { expand(modExpansions) }
    filesMatching("glowing-torchflower.mixins.json") {
        filter {
            it.replace("\"minVersion\": \"0.8\",", "\"minVersion\": \"0.8\", \"refmap\": \"glowing-torchflower.refmap.json\",")
        }
    }
    dependsOn("stonecutterGenerate")
}

tasks.named("createMinecraftArtifacts") {
    dependsOn(tasks.named("stonecutterGenerate"))
}

tasks.jar {
    manifest.attributes["MixinConfigs"] = "glowing-torchflower.mixins.json"
    from(rootProject.file("LICENSE"))
    dependsOn(tasks.shadowJar)
    from(zipTree(tasks.shadowJar.get().archiveFile)) {
        exclude("META-INF/MANIFEST.MF", "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
    }
    val mainOutputDirs = sourceSets.main.get().output.files
    exclude { element ->
        mainOutputDirs.any { element.file.toPath().startsWith(it.toPath()) }
    }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

val reobfJar = tasks.named<Jar>("reobfJar")

tasks.register<Copy>("collectJars") {
    group = "build"
    from(reobfJar.map { it.archiveFile })
    into(rootProject.layout.buildDirectory.dir("libs"))
    dependsOn("build", rootProject.tasks.named("cleanCollectedJars"))
}

publishMods {
    val modrinthToken = System.getenv("MODRINTH_TOKEN") ?: ""
    val curseforgeToken = System.getenv("CURSEFORGE_TOKEN") ?: ""
    val githubToken = System.getenv("GITHUB_TOKEN") ?: ""

    file = reobfJar.get().archiveFile
    dryRun = modrinthToken.isEmpty() || curseforgeToken.isEmpty() || githubToken.isEmpty()
    displayName = "${property("display_name")} ${project.version}"
    version = project.version.toString()
    changelog = rootProject.file("RELEASE_NOTE.md").readText()
    type = STABLE
    modLoaders.add("forge")

    val targets = property("supported_versions").toString().split(",")
    modrinth {
        projectId = "1S4LxcvL"
        accessToken = modrinthToken
        targets.forEach(minecraftVersions::add)
    }
    curseforge {
        projectId = "827288"
        accessToken = curseforgeToken
        targets.forEach(minecraftVersions::add)
        client.set(true)
        server.set(true)
    }
    github {
        accessToken = githubToken
        parent(rootProject.tasks.named("publishGithub"))
    }
}
