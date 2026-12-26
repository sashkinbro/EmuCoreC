// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

import javax.xml.parsers.DocumentBuilderFactory

plugins {
    alias(libs.plugins.android.library)
}

val generatedStrings = layout.buildDirectory.dir("generated/ps3ShellStrings")
val sourceAppResources = file("../../app/src/main/res")

val generatePs3ShellStrings = tasks.register("generatePs3ShellStrings") {
    inputs.dir(sourceAppResources)
    outputs.dir(generatedStrings)
    doLast {
        val outputRoot = generatedStrings.get().asFile
        outputRoot.deleteRecursively()
        val localeDirs = sourceAppResources.listFiles().orEmpty()
            .filter { it.isDirectory && (it.name == "values" || (it.name.startsWith("values-") && it.name != "values-night")) }
            .filter { it.resolve("strings.xml").isFile }
        check(localeDirs.any { it.name == "values" }) { "App default strings.xml missing" }
        fun parse(dir: File) = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(dir.resolve("strings.xml"))
        fun ps3Strings(doc: org.w3c.dom.Document): Map<String, String> {
            val nodes = doc.getElementsByTagName("string")
            val out = LinkedHashMap<String, String>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as org.w3c.dom.Element
                val name = el.getAttribute("name")
                if (name.startsWith("ps3_xmb_")) out[name] = el.textContent
            }
            return out
        }
        val required = ps3Strings(parse(localeDirs.first { it.name == "values" })).keys
        fun esc(v: String) = v
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace(Regex("(?<!\\\\)'"), "\\\\'")
            .replace(Regex("(?<!\\\\)\""), "\\\\\"")
        localeDirs.forEach { dir ->
            val found = ps3Strings(parse(dir))
            val missing = required - found.keys
            check(missing.isEmpty()) { "Missing $missing in ${dir.name}/strings.xml" }
            val body = required.joinToString("\n") { k -> "    <string name=\"$k\">${esc(found.getValue(k))}</string>" }
            outputRoot.resolve(dir.name).apply { mkdirs() }.resolve("strings.xml")
                .writeText("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n$body\n</resources>\n")
        }
    }
}

tasks.named("preBuild") {
    dependsOn(generatePs3ShellStrings)
}

android {
    namespace = "com.sbro.emucorec.nativeui.shell"
    compileSdk {
        version = release(37)
    }
    ndkVersion = "29.0.14206865"
    sourceSets.getByName("main").res.srcDir(generatedStrings.get().asFile)

    defaultConfig {
        minSdk = 29
        consumerProguardFiles("consumer-rules.pro")
        ndk {
            abiFilters += "arm64-v8a"
        }
        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DANDROID_STL=c++_static",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                )
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    externalNativeBuild {
        cmake {
            path = file("CMakeLists.txt")
            version = "3.22.1"
        }
    }
}
