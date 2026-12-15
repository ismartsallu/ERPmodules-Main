package com.erp.api.modules.zatca;

import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.DERPrintableString;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.X500NameBuilder;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.ExtensionsGenerator;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequestBuilder;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.Date;

public final class ZatcaCrypto {
    static {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    private ZatcaCrypto() {}

    public static String generatePrivateKeyPem() {
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC", BouncyCastleProvider.PROVIDER_NAME);
            kpg.initialize(new ECGenParameterSpec("secp256k1"), new SecureRandom());
            return toPem(kpg.generateKeyPair().getPrivate());
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate secp256k1 key", e);
        }
    }

    public static String toPem(Object obj) {
        try {
            StringWriter sw = new StringWriter();
            try (JcaPEMWriter pw = new JcaPEMWriter(sw)) {
                pw.writeObject(obj);
            }
            return sw.toString();
        } catch (Exception e) {
            throw new IllegalStateException("PEM encoding failed", e);
        }
    }

    public static PrivateKey readPrivateKey(String pem) {
        try (PEMParser parser = new PEMParser(new StringReader(pem))) {
            Object obj = parser.readObject();
            JcaPEMKeyConverter conv = new JcaPEMKeyConverter().setProvider(BouncyCastleProvider.PROVIDER_NAME);
            if (obj instanceof PEMKeyPair kp) return conv.getPrivateKey(kp.getPrivateKeyInfo());
            if (obj instanceof org.bouncycastle.asn1.pkcs.PrivateKeyInfo pkInfo) return conv.getPrivateKey(pkInfo);
            throw new IllegalStateException("Not an EC private key.");
        } catch (Exception e) {
            throw new IllegalStateException("Failed to read private key PEM", e);
        }
    }

    public static PublicKey publicKeyFromPrivate(PrivateKey priv) {
        try {
            if (priv instanceof org.bouncycastle.jce.interfaces.ECPrivateKey ecPriv) {
                org.bouncycastle.jce.spec.ECParameterSpec spec = ecPriv.getParameters();
                org.bouncycastle.math.ec.ECPoint q = spec.getG().multiply(ecPriv.getD()).normalize();
                KeyFactory kf = KeyFactory.getInstance("EC", BouncyCastleProvider.PROVIDER_NAME);
                return kf.generatePublic(new org.bouncycastle.jce.spec.ECPublicKeySpec(q, spec));
            }
            throw new IllegalStateException("Unsupported EC private key type.");
        } catch (Exception e) {
            throw new IllegalStateException("Failed to derive public key", e);
        }
    }

    public static byte[] sign(PrivateKey key, byte[] data) {
        try {
            Signature sig = Signature.getInstance("SHA256withECDSA", BouncyCastleProvider.PROVIDER_NAME);
            sig.initSign(key);
            sig.update(data);
            return sig.sign();
        } catch (Exception e) {
            throw new IllegalStateException("ECDSA signing failed", e);
        }
    }

    public static boolean verify(PublicKey pub, byte[] data, byte[] signature) {
        try {
            Signature sig = Signature.getInstance("SHA256withECDSA", BouncyCastleProvider.PROVIDER_NAME);
            sig.initVerify(pub);
            sig.update(data);
            return sig.verify(signature);
        } catch (Exception e) {
            throw new IllegalStateException("ECDSA verification failed", e);
        }
    }

    public static String certificateBase64FromToken(String binarySecurityToken) {
        return new String(Base64.getDecoder().decode(binarySecurityToken), StandardCharsets.UTF_8).trim();
    }

    public static X509Certificate parseCertificate(String certBase64) {
        try {
            byte[] der = Base64.getDecoder().decode(certBase64.trim());
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            return (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(der));
        } catch (Exception e) {
            throw new IllegalStateException("Invalid certificate base64", e);
        }
    }

    public static String templateName(ZatcaEnvironment e) {
        return switch (e) {
            case Sandbox -> "TSTZATCA-Code-Signing";
            case Simulation -> "PREZATCA-Code-Signing";
            case Production -> "ZATCA-Code-Signing";
        };
    }

    public static String buildCsrPem(
            String privateKeyPem,
            String commonName,
            String orgName,
            String orgUnit,
            String serialNumber,
            String vatNumber,
            String invoiceTypes,
            String registeredAddress,
            String businessCategory,
            ZatcaEnvironment env
    ) {
        try {
            PrivateKey priv = readPrivateKey(privateKeyPem);
            PublicKey pub = publicKeyFromPrivate(priv);

            X500Name subject = new X500NameBuilder(BCStyle.INSTANCE)
                    .addRDN(BCStyle.C, "SA")
                    .addRDN(BCStyle.OU, orgUnit)
                    .addRDN(BCStyle.O, orgName)
                    .addRDN(BCStyle.CN, commonName)
                    .build();

            X500Name dirName = new X500NameBuilder(BCStyle.INSTANCE)
                    .addRDN(BCStyle.SURNAME, serialNumber)
                    .addRDN(BCStyle.UID, vatNumber)
                    .addRDN(BCStyle.T, invoiceTypes)
                    .addRDN(new ASN1ObjectIdentifier("2.5.4.26"), registeredAddress)
                    .addRDN(BCStyle.BUSINESS_CATEGORY, businessCategory)
                    .build();

            ExtensionsGenerator ext = new ExtensionsGenerator();
            ext.addExtension(new ASN1ObjectIdentifier("1.3.6.1.4.1.311.20.2"), false, new DERPrintableString(templateName(env)));
            ext.addExtension(Extension.subjectAlternativeName, false, new GeneralNames(new GeneralName(GeneralName.directoryName, dirName)));

            JcaPKCS10CertificationRequestBuilder builder = new JcaPKCS10CertificationRequestBuilder(subject, pub);
            builder.addAttribute(PKCSObjectIdentifiers.pkcs_9_at_extensionRequest, ext.generate());
            ContentSigner signer = new JcaContentSignerBuilder("SHA256withECDSA")
                    .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                    .build(priv);
            PKCS10CertificationRequest csr = builder.build(signer);
            return toPem(csr);
        } catch (Exception e) {
            throw new IllegalStateException("CSR generation failed", e);
        }
    }

    public static String selfSignedCertificateBase64(String privateKeyPem, String cn) {
        try {
            PrivateKey priv = readPrivateKey(privateKeyPem);
            PublicKey pub = publicKeyFromPrivate(priv);
            X500Name name = new X500Name("CN=" + (cn == null ? "ERP-TEST" : cn));
            long now = System.currentTimeMillis();
            X509v3CertificateBuilder gen = new JcaX509v3CertificateBuilder(
                    name, BigInteger.valueOf(now),
                    new Date(now - 86_400_000L), new Date(now + 365L * 86_400_000L),
                    name, pub);
            ContentSigner signer = new JcaContentSignerBuilder("SHA256withECDSA")
                    .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                    .build(priv);
            X509Certificate cert = new JcaX509CertificateConverter()
                    .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                    .getCertificate(gen.build(signer));
            return Base64.getEncoder().encodeToString(cert.getEncoded());
        } catch (Exception e) {
            throw new IllegalStateException("Self-signed cert failed", e);
        }
    }
}
