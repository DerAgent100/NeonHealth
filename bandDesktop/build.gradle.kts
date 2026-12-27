plugins { `java-library` }

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

// Gleicher Gadgetbridge-Protokollkern wie auf dem Handy, mit lokaler JVM-Plattformschicht.
sourceSets.main { java.srcDir("../huawei/src/main/java") }
dependencies {
    api("org.jetbrains.kotlin:kotlin-stdlib:${libs.versions.kotlin.get()}")
    api("org.slf4j:slf4j-api:2.0.17")
    api("com.google.code.gson:gson:2.13.1")
    api("org.apache.commons:commons-lang3:3.17.0")
    implementation("org.json:json:20180813")
}

// Windows SDK und lokaler .NET-Framework-Compiler, keine heruntergeladene EXE.
val gattExe = layout.buildDirectory.file("winrt/NeonBandGatt.exe")
val buildGatt by tasks.registering(Exec::class) {
    val source = file("src/ble/BandGatt.cs")
    inputs.file(source)
    outputs.file(gattExe)
    val sdk = File(System.getenv("ProgramFiles(x86)") ?: "", "Windows Kits/10/UnionMetadata")
    val metadata = sdk.listFiles()?.sortedDescending()?.map { it.resolve("Facade/Windows.winmd") }?.firstOrNull { it.isFile }
    val contracts = listOf("FoundationContract", "UniversalApiContract").map { name ->
        val contract = "Windows.Foundation.$name"
        val version = metadata?.parentFile?.parentFile?.name
        val folder = sdk.parentFile.resolve("References/$version/$contract")
        folder.listFiles()?.maxByOrNull { it.name.substringBefore(".").toInt() }?.resolve("$contract.winmd")
    }
    val fx = File(System.getenv("WINDIR") ?: "", "Microsoft.NET/Framework64/v4.0.30319")
    doFirst {
        require(metadata != null) { "Windows 10 oder 11 SDK für den Bluetooth-Helfer installieren." }
        gattExe.get().asFile.parentFile.mkdirs()
    }
    commandLine(fx.resolve("csc.exe"), "/nologo", "/out:${gattExe.get().asFile}",
        "/r:$metadata", "/r:${contracts[0]}", "/r:${contracts[1]}", "/r:${fx.resolve("System.Runtime.dll")}",
        "/r:${fx.resolve("System.Runtime.InteropServices.WindowsRuntime.dll")}",
        "/r:${fx.resolve("System.Runtime.WindowsRuntime.dll")}", source)
}
tasks.processResources {
    dependsOn(buildGatt)
    from(gattExe)
}
