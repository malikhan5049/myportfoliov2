package com.okta.developer.mfg.service.importer.live;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Hardened DOM parser for WordPress RSS 2.0 feeds ({@code <rss><channel><item>}). DTDs and external entities are
 * disabled so untrusted feed XML cannot trigger XXE or remote fetches. Malformed XML, a blank document, a non-RSS
 * root or a missing {@code <channel>} throw {@link IllegalArgumentException}; an empty channel yields an empty list.
 */
public final class RssFeedParser {

    private RssFeedParser() {}

    public static List<RssItem> parse(String xml) {
        if (xml == null || xml.isBlank()) {
            throw new IllegalArgumentException("RSS XML is blank");
        }
        return parseSource(new InputSource(new StringReader(xml)));
    }

    public static List<RssItem> parse(byte[] xml) {
        if (xml == null || xml.length == 0) {
            throw new IllegalArgumentException("RSS XML is blank");
        }
        return parseSource(new InputSource(new ByteArrayInputStream(xml)));
    }

    private static List<RssItem> parseSource(InputSource source) {
        try {
            DocumentBuilder builder = newDocumentBuilder();
            Document document = builder.parse(source);
            return toItems(document);
        } catch (SAXException | IOException | ParserConfigurationException e) {
            throw new IllegalArgumentException("Invalid RSS XML: " + e.getMessage(), e);
        }
    }

    private static DocumentBuilder newDocumentBuilder() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(false);
        factory.setValidating(false);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setErrorHandler(new StrictErrorHandler());
        return builder;
    }

    private static List<RssItem> toItems(Document document) {
        Element root = document.getDocumentElement();
        if (root == null || !"rss".equals(root.getTagName())) {
            String found = root == null ? "missing root element" : "root <" + root.getTagName() + ">";
            throw new IllegalArgumentException("Not an RSS 2.0 document: " + found);
        }
        Element channel = firstChildElement(root, "channel");
        if (channel == null) {
            throw new IllegalArgumentException("RSS document has no <channel> element");
        }
        List<RssItem> items = new ArrayList<>();
        for (Element item : childElements(channel, "item")) {
            items.add(
                new RssItem(
                    items.size(),
                    text(item, "title"),
                    text(item, "link"),
                    text(item, "guid"),
                    text(item, "pubDate"),
                    categoryTexts(item),
                    text(item, "description")
                )
            );
        }
        return List.copyOf(items);
    }

    private static String text(Element parent, String tagName) {
        Element child = firstChildElement(parent, tagName);
        if (child == null) {
            return null;
        }
        String value = child.getTextContent();
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static List<String> categoryTexts(Element item) {
        List<String> categories = new ArrayList<>();
        for (Element category : childElements(item, "category")) {
            String value = category.getTextContent();
            if (value != null) {
                String trimmed = value.trim();
                if (!trimmed.isEmpty()) {
                    categories.add(trimmed);
                }
            }
        }
        return categories;
    }

    private static Element firstChildElement(Element parent, String tagName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE && tagName.equals(node.getNodeName())) {
                return (Element) node;
            }
        }
        return null;
    }

    private static List<Element> childElements(Element parent, String tagName) {
        List<Element> elements = new ArrayList<>();
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE && tagName.equals(node.getNodeName())) {
                elements.add((Element) node);
            }
        }
        return elements;
    }

    private static final class StrictErrorHandler implements ErrorHandler {

        @Override
        public void warning(SAXParseException exception) {
            // warnings are not fatal for feed parsing
        }

        @Override
        public void error(SAXParseException exception) throws SAXException {
            throw exception;
        }

        @Override
        public void fatalError(SAXParseException exception) throws SAXException {
            throw exception;
        }
    }
}
