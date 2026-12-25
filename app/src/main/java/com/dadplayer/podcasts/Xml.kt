package com.dadplayer.podcasts

import java.io.InputStream
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

/** Parses untrusted XML. External entities resolve to nothing, so a document can't read files or make requests (XXE). */
internal fun parseXml(input: InputStream, handler: DefaultHandler) {
    val reader = SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser().xmlReader
    reader.contentHandler = handler
    reader.errorHandler = handler
    reader.setEntityResolver { _, _ -> InputSource(StringReader("")) }
    reader.parse(InputSource(input))
}
