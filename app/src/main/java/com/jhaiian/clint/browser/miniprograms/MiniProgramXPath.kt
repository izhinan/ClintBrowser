package com.jhaiian.clint.browser.miniprograms

import org.jsoup.helper.W3CDom
import org.w3c.dom.Node
import org.w3c.dom.NodeList
import javax.xml.xpath.XPathConstants
import javax.xml.xpath.XPathExpressionException
import javax.xml.xpath.XPathFactory

/**
 * XPath 1.0 evaluation for HTML documents.
 *
 * Jsoup first repairs/parses the input as HTML; W3CDom then provides a W3C DOM
 * tree for the platform XPath engine. This keeps XPath node semantics separate
 * from the CSS-style pdfh/pdfa selector implementation.
 */
internal object MiniProgramXPath {

    private const val MAX_EXPRESSION_LENGTH = 4096

    fun evaluate(html: String, expression: String, baseUrl: String): List<String> {
        val exp = expression.trim()
        require(exp.isNotEmpty()) { "XPath 表达式不能为空" }
        require(exp.length <= MAX_EXPRESSION_LENGTH) { "XPath 表达式太长" }

        val jsoupDocument = MiniProgramSelectors.parseDocument(html, baseUrl)
        val dom = W3CDom().namespaceAware(false).fromJsoup(jsoupDocument)
        val xpath = XPathFactory.newInstance().newXPath()

        // Node-set expressions are the normal XPath path. If the expression
        // is scalar (string/count/boolean/arithmetic), evaluate it as STRING.
        // Invalid expressions fail both evaluations and are reported to caller.
        val nodeSet = try {
            xpath.evaluate(exp, dom, XPathConstants.NODESET) as NodeList
        } catch (nodeSetError: XPathExpressionException) {
            val scalar = try {
                xpath.evaluate(exp, dom, XPathConstants.STRING) as String
            } catch (scalarError: XPathExpressionException) {
                scalarError.addSuppressed(nodeSetError)
                throw IllegalArgumentException("XPath 表达式无效：${scalarError.message}", scalarError)
            }
            return listOf(scalar)
        }

        return buildList(nodeSet.length) {
            for (index in 0 until nodeSet.length) {
                add(nodeValue(nodeSet.item(index)))
            }
        }
    }

    private fun nodeValue(node: Node): String = when (node.nodeType) {
        Node.ATTRIBUTE_NODE -> node.nodeValue.orEmpty()
        Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> node.nodeValue.orEmpty()
        Node.ELEMENT_NODE, Node.DOCUMENT_NODE -> node.textContent.orEmpty()
        else -> node.nodeValue ?: node.textContent.orEmpty()
    }
}
