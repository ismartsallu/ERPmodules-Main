package com.erp.api.modules.zatca;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HexFormat;

public final class InvoiceSigner {
    private static final String DS_NS = "http://www.w3.org/2000/09/xmldsig#";
    private static final String XADES_NS = "http://uri.etsi.org/01903/v1.3.2#";
    private static final String SIG_NS = "urn:oasis:names:specification:ubl:schema:xsd:CommonSignatureComponents-2";
    private static final String SAC_NS = "urn:oasis:names:specification:ubl:schema:xsd:SignatureAggregateComponents-2";
    private static final String SBC_NS = "urn:oasis:names:specification:ubl:schema:xsd:SignatureBasicComponents-2";
    private static final DateTimeFormatter SIGN_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private InvoiceSigner() {}

    public record SignedInvoice(String xml, String invoiceHash, String signature, String qr) {}

    private static String hexB64(byte[] digest) {
        String hex = HexFormat.of().formatHex(digest);
        return Base64.getEncoder().encodeToString(hex.getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static SignedInvoice sign(UblBuilder.UblInvoice inv, String unsignedXml, String privateKeyPem, String certificateBase64, Instant signingTime) {
        try {
            PrivateKey key = ZatcaCrypto.readPrivateKey(privateKeyPem);
            X509Certificate cert = ZatcaCrypto.parseCertificate(certificateBase64);
            byte[] hashBytes = InvoiceHasher.digestBytes(unsignedXml);
            String hash = Base64.getEncoder().encodeToString(hashBytes);
            byte[] sigBytes = ZatcaCrypto.sign(key, hashBytes);
            String sigB64 = Base64.getEncoder().encodeToString(sigBytes);

            String certDigest = hexB64(sha256(certificateBase64.getBytes(StandardCharsets.UTF_8)));
            String issuer = cert.getIssuerX500Principal().getName("RFC2253");

            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            Document doc = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(unsignedXml.getBytes(StandardCharsets.UTF_8)));

            Element props = el(doc, XADES_NS, "xades:SignedProperties");
            props.setAttribute("xmlns:xades", XADES_NS);
            props.setAttribute("xmlns:ds", DS_NS);
            props.setAttribute("Id", "xadesSignedProperties");
            Element ssp = add(doc, props, XADES_NS, "xades:SignedSignatureProperties");
            addText(doc, ssp, XADES_NS, "xades:SigningTime", SIGN_TIME_FMT.format(signingTime));
            Element sc = add(doc, ssp, XADES_NS, "xades:SigningCertificate");
            Element certEl = add(doc, sc, XADES_NS, "xades:Cert");
            Element cd = add(doc, certEl, XADES_NS, "xades:CertDigest");
            Element cdm = add(doc, cd, DS_NS, "ds:DigestMethod");
            cdm.setAttribute("Algorithm", "http://www.w3.org/2001/04/xmlenc#sha256");
            addText(doc, cd, DS_NS, "ds:DigestValue", certDigest);
            Element is = add(doc, certEl, XADES_NS, "xades:IssuerSerial");
            addText(doc, is, DS_NS, "ds:X509IssuerName", issuer);
            addText(doc, is, DS_NS, "ds:X509SerialNumber", cert.getSerialNumber().toString());

            Document pd = dbf.newDocumentBuilder().newDocument();
            pd.appendChild(pd.importNode(props, true));
            String propsDigest = hexB64(sha256(InvoiceHasher.c14n(pd)));

            String sha256Alg = "http://www.w3.org/2001/04/xmlenc#sha256";
            String c14nAlg = "http://www.w3.org/2006/12/xml-c14n11";
            String xpathAlg = "http://www.w3.org/TR/1999/REC-xpath-19991116";

            Element signature = el(doc, DS_NS, "ds:Signature");
            signature.setAttribute("xmlns:ds", DS_NS);
            signature.setAttribute("Id", "signature");

            Element signedInfo = add(doc, signature, DS_NS, "ds:SignedInfo");
            Element cm = add(doc, signedInfo, DS_NS, "ds:CanonicalizationMethod");
            cm.setAttribute("Algorithm", c14nAlg);
            Element sm = add(doc, signedInfo, DS_NS, "ds:SignatureMethod");
            sm.setAttribute("Algorithm", "http://www.w3.org/2001/04/xmldsig-more#ecdsa-sha256");

            Element ref1 = add(doc, signedInfo, DS_NS, "ds:Reference");
            ref1.setAttribute("Id", "invoiceSignedData");
            ref1.setAttribute("URI", "");
            Element txs = add(doc, ref1, DS_NS, "ds:Transforms");
            addXPathTx(doc, txs, xpathAlg, "not(//ancestor-or-self::ext:UBLExtensions)");
            addXPathTx(doc, txs, xpathAlg, "not(//ancestor-or-self::cac:Signature)");
            addXPathTx(doc, txs, xpathAlg, "not(//ancestor-or-self::cac:AdditionalDocumentReference[cbc:ID='QR'])");
            Element txc14n = add(doc, txs, DS_NS, "ds:Transform");
            txc14n.setAttribute("Algorithm", c14nAlg);
            Element dm1 = add(doc, ref1, DS_NS, "ds:DigestMethod");
            dm1.setAttribute("Algorithm", sha256Alg);
            addText(doc, ref1, DS_NS, "ds:DigestValue", hash);

            Element ref2 = add(doc, signedInfo, DS_NS, "ds:Reference");
            ref2.setAttribute("Type", "http://www.w3.org/2000/09/xmldsig#SignatureProperties");
            ref2.setAttribute("URI", "#xadesSignedProperties");
            Element dm2 = add(doc, ref2, DS_NS, "ds:DigestMethod");
            dm2.setAttribute("Algorithm", sha256Alg);
            addText(doc, ref2, DS_NS, "ds:DigestValue", propsDigest);

            addText(doc, signature, DS_NS, "ds:SignatureValue", sigB64);
            Element keyInfo = add(doc, signature, DS_NS, "ds:KeyInfo");
            Element x509Data = add(doc, keyInfo, DS_NS, "ds:X509Data");
            addText(doc, x509Data, DS_NS, "ds:X509Certificate", certificateBase64);

            Element obj = add(doc, signature, DS_NS, "ds:Object");
            Element qp = add(doc, obj, XADES_NS, "xades:QualifyingProperties");
            qp.setAttribute("xmlns:xades", XADES_NS);
            qp.setAttribute("Target", "signature");
            qp.appendChild(props);

            Element ublExts = el(doc, UblBuilder.EXT_NS, "ext:UBLExtensions");
            Element ublExt = add(doc, ublExts, UblBuilder.EXT_NS, "ext:UBLExtension");
            addText(doc, ublExt, UblBuilder.EXT_NS, "ext:ExtensionURI", "urn:oasis:names:specification:ubl:dsig:enveloped:xades");
            Element extContent = add(doc, ublExt, UblBuilder.EXT_NS, "ext:ExtensionContent");
            Element ublDocSigs = add(doc, extContent, SIG_NS, "sig:UBLDocumentSignatures");
            ublDocSigs.setAttribute("xmlns:sig", SIG_NS);
            ublDocSigs.setAttribute("xmlns:sac", SAC_NS);
            ublDocSigs.setAttribute("xmlns:sbc", SBC_NS);
            Element sigInfo = add(doc, ublDocSigs, SAC_NS, "sac:SignatureInformation");
            addText(doc, sigInfo, UblBuilder.CBC_NS, "cbc:ID", "urn:oasis:names:specification:ubl:signature:1");
            addText(doc, sigInfo, SBC_NS, "sbc:ReferencedSignatureID", "urn:oasis:names:specification:ubl:signature:Invoice");
            sigInfo.appendChild(signature);

            String qr = QrTlv.build(
                    inv.seller().name(), inv.seller().vatNumber(), inv.timestamp(),
                    UblBuilder.m(inv.taxInclusive()), UblBuilder.m(inv.taxTotal()), hash,
                    sigBytes, cert.getPublicKey().getEncoded(),
                    inv.kind() == ZatcaInvoiceKind.Simplified ? cert.getSignature() : null);

            Element root = doc.getDocumentElement();
            root.insertBefore(ublExts, root.getFirstChild());

            Element pihNode = findPihNode(root);
            Element qrRef = el(doc, UblBuilder.CAC_NS, "cac:AdditionalDocumentReference");
            addText(doc, qrRef, UblBuilder.CBC_NS, "cbc:ID", "QR");
            Element qrAtt = add(doc, qrRef, UblBuilder.CAC_NS, "cac:Attachment");
            Element qrBin = addText(doc, qrAtt, UblBuilder.CBC_NS, "cbc:EmbeddedDocumentBinaryObject", qr);
            qrBin.setAttribute("mimeCode", "text/plain");

            Element stub = el(doc, UblBuilder.CAC_NS, "cac:Signature");
            addText(doc, stub, UblBuilder.CBC_NS, "cbc:ID", "urn:oasis:names:specification:ubl:signature:Invoice");
            addText(doc, stub, UblBuilder.CBC_NS, "cbc:SignatureMethod", "urn:oasis:names:specification:ubl:dsig:enveloped:xades");

            Node afterPih = pihNode.getNextSibling();
            root.insertBefore(qrRef, afterPih);
            root.insertBefore(stub, qrRef.getNextSibling());

            return new SignedInvoice(UblBuilder.serialize(doc), hash, sigB64, qr);
        } catch (Exception e) {
            throw new IllegalStateException("Invoice signing failed", e);
        }
    }

    private static Element findPihNode(Element root) {
        var nodes = root.getElementsByTagNameNS(UblBuilder.CAC_NS, "AdditionalDocumentReference");
        for (int i = 0; i < nodes.getLength(); i++) {
            Element el = (Element) nodes.item(i);
            var ids = el.getElementsByTagNameNS(UblBuilder.CBC_NS, "ID");
            if (ids.getLength() > 0 && "PIH".equals(ids.item(0).getTextContent())) return el;
        }
        throw new IllegalStateException("PIH node missing from unsigned invoice");
    }

    private static Element el(Document d, String ns, String qname) {
        return d.createElementNS(ns, qname);
    }

    private static Element add(Document d, Element parent, String ns, String qname) {
        Element c = el(d, ns, qname);
        parent.appendChild(c);
        return c;
    }

    private static Element addText(Document d, Element parent, String ns, String qname, String text) {
        Element c = add(d, parent, ns, qname);
        c.setTextContent(text == null ? "" : text);
        return c;
    }

    private static void addXPathTx(Document d, Element txs, String alg, String expr) {
        Element tx = add(d, txs, DS_NS, "ds:Transform");
        tx.setAttribute("Algorithm", alg);
        addText(d, tx, DS_NS, "ds:XPath", expr);
    }
}
