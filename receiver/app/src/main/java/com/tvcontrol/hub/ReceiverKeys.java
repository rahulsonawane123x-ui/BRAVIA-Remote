package com.tvcontrol.hub;

import android.security.keystore.*;
import android.util.Base64;
import java.math.BigInteger;
import java.net.Socket;
import java.security.*;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Date;
import javax.net.ssl.*;
import javax.security.auth.x500.X500Principal;

/** The TLS handshake proves key ownership. Only the local approval dialog can authorize a new client. */
final class ReceiverKeys extends X509ExtendedKeyManager implements X509TrustManager {
    static final String ID="bravia_receiver_3";
    private final PrivateKey privateKey;
    private final X509Certificate cert;
    ReceiverKeys()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(ID)){
            KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA","AndroidKeyStore");
            generator.initialize(new KeyGenParameterSpec.Builder(ID,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
                .setKeySize(2048).setCertificateSubject(new X500Principal("CN=BRAVIA Link"))
                .setCertificateSerialNumber(new BigInteger(100,new SecureRandom()).add(BigInteger.ONE))
                .setCertificateNotBefore(new Date(946684800000L)).setCertificateNotAfter(new Date(2524608000000L))
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                .setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512,KeyProperties.DIGEST_NONE)
                .build());
            generator.generateKeyPair();
        }
        privateKey=(PrivateKey)ks.getKey(ID,null);cert=(X509Certificate)ks.getCertificate(ID);
    }
    SSLServerSocket listen()throws Exception{
        SSLContext context=SSLContext.getInstance("TLS");
        context.init(new KeyManager[]{this},new TrustManager[]{this},new SecureRandom());
        SSLServerSocket server=(SSLServerSocket)context.getServerSocketFactory().createServerSocket(8765,8);
        server.setNeedClientAuth(true);return server;
    }
    static String peer(SSLSocket s)throws Exception{
        byte[] encoded=s.getSession().getPeerCertificates()[0].getPublicKey().getEncoded();
        return Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(encoded),Base64.NO_WRAP);
    }
    public void checkServerTrusted(X509Certificate[] c,String auth)throws CertificateException{throw new CertificateException();}
    public void checkClientTrusted(X509Certificate[] c,String auth)throws CertificateException{
        if(c==null||c.length!=1||!"RSA".equals(c[0].getPublicKey().getAlgorithm()))throw new CertificateException();
        try{c[0].checkValidity();c[0].verify(c[0].getPublicKey());}
        catch(GeneralSecurityException e){throw new CertificateException(e);}
    }
    public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
    public String chooseServerAlias(String type,Principal[] p,Socket s){return "RSA".equals(type)?ID:null;}
    public String chooseEngineServerAlias(String type,Principal[] p,SSLEngine e){return chooseServerAlias(type,p,null);}
    public String[] getServerAliases(String type,Principal[] issuers){return "RSA".equals(type)?new String[]{ID}:null;}
    public String chooseClientAlias(String[] type,Principal[] p,Socket s){return null;}
    public String[] getClientAliases(String type,Principal[] p){return null;}
    public PrivateKey getPrivateKey(String a){return ID.equals(a)?privateKey:null;}
    public X509Certificate[] getCertificateChain(String a){return ID.equals(a)?new X509Certificate[]{cert}:null;}
}
