plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.android) apply false
}

// Versões travadas em gradle.lockfile, para toda montagem usar exatamente as mesmas bibliotecas.
// Ao mudar uma versão, refaça as travas: ./gradlew resolveAndLockAll --write-locks
allprojects {
    dependencyLocking {
        lockAllConfigurations()
        // Mudam com o sistema em que se monta.
        ignoredDependencies.addAll(listOf("org.jetbrains.compose.desktop:desktop-jvm-*", "org.jetbrains.skiko:skiko-awt-runtime-*"))
    }
    tasks.register("resolveAndLockAll") {
        notCompatibleWithConfigurationCache("Resolve todas as configurações")
        doFirst { require(gradle.startParameter.isWriteDependencyLocks) { "Use com --write-locks" } }
        doLast { configurations.filter { it.isCanBeResolved }.forEach { it.incoming.resolutionResult.root } }
    }
}
