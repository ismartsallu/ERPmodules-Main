package com.erp.api.modules.zatca;

import org.apache.xml.security.Init;
import org.apache.xml.security.c14n.Canonicalizer;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.namespace.NamespaceContext;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

public final class InvoiceHasher {
    static {
        Init.init();
    }

    private InvoiceHasher() {}

    public static byte[] canonical(String xml) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            Document doc = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

            XPath xp = XPathFactory.newInstance().newXPath();
            xp.setNamespaceContext(new NamespaceContext() {
                @Override
                public String getNamespaceURI(String prefix) {
                    return switch (prefix) {
                        case "ext" -> UblBuilder.EXT_NS;
                        case "cac" -> UblBuilder.CAC_NS;
                        case "cbc" -> UblBuilder.CBC_NS;
                        default -> null;
                    };
                }
                @Override public String getPrefix(String ns) { return null; }
                @Override public Iterator<String> getPrefixes(String ns) { return Collections.emptyIterator(); }
            });

            for (String path : List.of("//ext:UBLExtensions", "/*/cac:Signature", "//cac:AdditionalDocumentReference[cbc:ID='QR']")) {
                NodeList list = (NodeList) xp.evaluate(path, doc, XPathConstants.NODESET);
                List<Node> remove = new ArrayList<>();
                for (int i = 0; i < list.getLength(); i++) remove.add(list.item(i));
                for (Node n : remove) {
                    if (n.getParentNode() != null) n.getParentNode().removeChild(n);
                }
            }
            return c14n(doc);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to canonicalize invoice XML", e);
        }
    }

    public static byte[] c14n(Node node) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Canonicalizer canon = Canonicalizer.getInstance(Canonicalizer.ALGO_ID_C14N11_OMIT_COMMENTS);
            canon.canonicalizeSubtree(node, baos);
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("C14N failed", e);
        }
    }

    public static byte[] digestBytes(String xml) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(canonical(xml));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String hash(String xml) {
        return Base64.getEncoder().encodeToString(digestBytes(xml));
    }
}
