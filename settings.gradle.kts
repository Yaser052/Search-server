pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "Global Stratum Hunter"

include(
  ":app",
  ":core",
  ":discovery-engine",
  ":source-adapters",
  ":coin-registry",
  ":pool-registry",
  ":endpoint-extractor",
  ":endpoint-validator",
  ":stratum-client",
  ":network-benchmark",
  ":ranking-engine",
  ":local-database",
  ":backend-client"
)
