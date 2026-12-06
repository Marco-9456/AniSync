package com.anisync.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class BackupRulesTest {

    /** Preferences files that describe this phone, so a restore onto another one must not carry them. */
    private val deviceBound = setOf("freshness.xml", "request_ledger.xml", "planning_premieres.xml")

    @Test
    fun `cloud backup leaves out what describes this phone`() {
        assertEquals(deviceBound, excludedPrefs("data_extraction_rules.xml", "cloud-backup"))
    }

    @Test
    fun `device transfer leaves out what describes this phone`() {
        assertEquals(deviceBound, excludedPrefs("data_extraction_rules.xml", "device-transfer"))
    }

    @Test
    fun `the Android 11 rules leave out what describes this phone`() {
        assertEquals(deviceBound, excludedPrefs("backup_rules.xml", null))
    }

    /** The shared preferences files a rule file excludes, in [section] or in the whole file. */
    private fun excludedPrefs(file: String, section: String?): Set<String> {
        val dir = File("src/main/res/xml")
        assertTrue("Run from the app module, ${dir.absolutePath} is missing", dir.isDirectory)
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(dir, file))
        val root = if (section == null) {
            document.documentElement
        } else {
            document.getElementsByTagName(section).item(0) as Element
        }
        val excludes = root.getElementsByTagName("exclude")
        return (0 until excludes.length)
            .map { excludes.item(it) as Element }
            .filter { it.getAttribute("domain") == "sharedpref" }
            .map { it.getAttribute("path") }
            .toSet()
    }
}
