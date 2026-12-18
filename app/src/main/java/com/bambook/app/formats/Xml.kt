package com.bambook.app.formats

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory

internal object Xml {
    fun parse(input: InputStream): Document {
        val f = DocumentBuilderFactory.newInstance()
        f.isNamespaceAware = false
        f.isValidating = false
        runCatching { f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        return input.use { f.newDocumentBuilder().parse(it) }
    }

    fun parse(file: File): Document = parse(file.inputStream())
}

internal fun Node.localName2(): String = nodeName.substringAfter(':').lowercase()

internal fun Element.childElements(name: String? = null): List<Element> {
    val out = mutableListOf<Element>()
    val nl = childNodes
    for (i in 0 until nl.length) {
        val n = nl.item(i)
        if (n is Element && (name == null || n.localName2() == name)) out += n
    }
    return out
}

internal fun Element.descendants(name: String): List<Element> {
    val out = mutableListOf<Element>()
    fun walk(e: Element) {
        for (c in e.childElements()) {
            if (c.localName2() == name) out += c
            walk(c)
        }
    }
    walk(this)
    return out
}

internal fun Element.first(name: String): Element? = descendants(name).firstOrNull()

internal fun Element.attr(name: String): String? {
    val a = attributes
    for (i in 0 until a.length) {
        val n = a.item(i)
        if (n.nodeName.substringAfter(':').equals(name, true) || n.nodeName.equals(name, true)) return n.nodeValue
    }
    return null
}
