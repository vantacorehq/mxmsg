package mxmsg;

import java.io.StringReader;
import java.io.StringWriter;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

final class Xmls {
    static final int MAX = 1_000_000;

    private Xmls() {}

    static Document parse(String xml) {
        if (xml == null || xml.length() > MAX) {
            throw new MxException("BAD_XML", "size");
        }
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var b = f.newDocumentBuilder();
            b.setErrorHandler(new org.xml.sax.ErrorHandler() {
                public void warning(org.xml.sax.SAXParseException e) {}
                public void error(org.xml.sax.SAXParseException e) throws org.xml.sax.SAXException { throw e; }
                public void fatalError(org.xml.sax.SAXParseException e) throws org.xml.sax.SAXException { throw e; }
            });
            Document doc = b.parse(new InputSource(new StringReader(xml)));
            doc.getDocumentElement().normalize();
            return doc;
        } catch (MxException e) {
            throw e;
        } catch (Exception e) {
            throw new MxException("BAD_XML", "not readable");
        }
    }

    static String emit(Document doc) {
        try {
            TransformerFactory tf = TransformerFactory.newInstance();
            tf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            var t = tf.newTransformer();
            t.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
            t.setOutputProperty(OutputKeys.INDENT, "no");
            StringWriter w = new StringWriter();
            t.transform(new DOMSource(doc), new StreamResult(w));
            return w.toString();
        } catch (Exception e) {
            throw new MxException("BAD_XML", "not writable");
        }
    }

    static Element child(Element parent, String ns, String name) {
        Element found = null;
        var kids = parent.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            Node n = kids.item(i);
            if (n.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            Element e = (Element) n;
            if (name.equals(e.getLocalName()) && ns.equals(e.getNamespaceURI())) {
                if (found != null) {
                    throw new MxException("BAD_XML", "duplicate " + name);
                }
                found = e;
            }
        }
        return found;
    }

    static Element need(Element parent, String ns, String name) {
        Element e = child(parent, ns, name);
        if (e == null) {
            throw new MxException("BAD_XML", "missing " + name);
        }
        return e;
    }

    static String leaf(Element e) {
        var kids = e.getChildNodes();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < kids.getLength(); i++) {
            Node n = kids.item(i);
            if (n.getNodeType() == Node.ELEMENT_NODE) {
                throw new MxException("BAD_XML", "nested in " + e.getLocalName());
            }
            if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
                sb.append(n.getNodeValue());
            }
        }
        return sb.toString().trim();
    }

    static void noExtras(Element parent, String ns, String... names) {
        var kids = parent.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            Node n = kids.item(i);
            if (n.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            Element e = (Element) n;
            if (!ns.equals(e.getNamespaceURI())) {
                throw new MxException("BAD_XML", "unexpected " + e.getLocalName());
            }
            boolean ok = false;
            for (String name : names) {
                if (name.equals(e.getLocalName())) {
                    ok = true;
                    break;
                }
            }
            if (!ok) {
                throw new MxException("BAD_XML", "unexpected " + e.getLocalName());
            }
        }
    }
}
