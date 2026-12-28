package com.tvcontrol.remote;

import android.security.keystore.*;
import android.util.Base64;
import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.security.*;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.*;
import javax.net.ssl.*;
import javax.security.auth.x500.X500Principal;

/** Per-pairing TLS client certificate. The private key never leaves Android Keystore. */
final class Identity extends X509ExtendedKeyManager {
    private final String alias;
    private final PrivateKey key;
    private final X509Certificate cert;
    private final SSLContext context;
    private static KeyStore store()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);return ks;
    }
    static void remove(String alias)throws Exception{
        if(alias.startsWith("bravia_v2_"))store().deleteEntry(alias);
    }
    static void clean(String saved)throws Exception{
        KeyStore ks=store();
        for(String name:Collections.list(ks.aliases())){
            if((name.startsWith("bravia_v2_") && !name.equals(saved)))ks.deleteEntry(name);
        }
    }
    Identity(String alias,String pin,boolean initial)throws Exception{
        this.alias=alias;
        if(initial && !store().containsAlias(alias)){
            KeyPairGenerator gen=KeyPairGenerator.getInstance("RSA","AndroidKeyStore");
            gen.initialize(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
                .setKeySize(2048).setCertificateSubject(new X500Principal("CN=BRAVIA Remote"))
                .setCertificateSerialNumber(new BigInteger(96,new SecureRandom()).add(BigInteger.ONE))
                .setCertificateNotBefore(new Date(946684800000L)).setCertificateNotAfter(new Date(2524608000000L))
                // Conscrypt supplies a pre-encoded TLS CertificateVerify block to the signing key.
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                .setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512,KeyProperties.DIGEST_NONE)
                .build());
            gen.generateKeyPair();
        }else if(!initial && pin.isEmpty())throw new CertificateException("Missing TV identity");
        KeyStore ks=store();
        key=(PrivateKey)ks.getKey(alias,null);cert=(X509Certificate)ks.getCertificate(alias);
        if(key==null||cert==null)throw new KeyStoreException("Missing phone identity");
        X509TrustManager trust=new X509TrustManager(){
            @Override public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
            @Override public void checkClientTrusted(X509Certificate[] chain,String type)throws CertificateException{throw new CertificateException();}
            @Override public void checkServerTrusted(X509Certificate[] chain,String type)throws CertificateException{
                if(chain==null || chain.length==0 || !(chain[0].getPublicKey() instanceof RSAPublicKey))
                    throw new CertificateException("Invalid TV certificate");
                // Initial trust is established only after the TV confirms its on-screen code.
                if(!initial && !fingerprint(chain[0]).equals(pin))throw new CertificateException("TV identity changed");
            }
        };
        context=SSLContext.getInstance("TLS");
        context.init(new KeyManager[]{this},new TrustManager[]{trust},new SecureRandom());
    }
    private static String fingerprint(X509Certificate c)throws CertificateException{
        try{return Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(c.getPublicKey().getEncoded()),Base64.NO_WRAP);}
        catch(NoSuchAlgorithmException e){throw new CertificateException(e);}
    }
    String phoneCheck()throws CertificateException{return fingerprint(cert).substring(0,6);}
    static String fingerprint(SSLSocket s)throws Exception{return fingerprint(peer(s));}
    private static X509Certificate peer(SSLSocket s)throws SSLPeerUnverifiedException{
        return (X509Certificate)s.getSession().getPeerCertificates()[0];
    }
    SSLSocket layer(Socket raw,String host,int port,int timeout)throws IOException{
        SSLSocket s=(SSLSocket)context.getSocketFactory().createSocket(raw,host,port,true);
        s.setSoTimeout(timeout);s.startHandshake();return s;
    }
    SSLSocket open(InetAddress address,int port)throws IOException{
        return open(address,port,14000);
    }
    SSLSocket open(InetAddress address,int port,int timeout)throws IOException{
        SSLSocket socket=(SSLSocket)context.getSocketFactory().createSocket();
        try{
            socket.setTcpNoDelay(true);
            socket.connect(new InetSocketAddress(address,port),3100);
            socket.setSoTimeout(timeout);socket.startHandshake();return socket;
        }catch(IOException|RuntimeException e){try{socket.close();}catch(Exception ignored){}throw e;}
    }
    private static void update(MessageDigest digest,BigInteger n){
        byte[] v=n.toByteArray();int skip=v[0]==0?1:0;
        digest.update(v,skip,v.length-skip);
    }
    /** Standard Google TV pairing proof for the six characters entered by the user. */
    byte[] proof(SSLSocket socket,String code)throws Exception{
        if(!code.matches("[A-Fa-f0-9]{6}"))return null;
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        for(X509Certificate c:new X509Certificate[]{cert,peer(socket)}){
            RSAPublicKey rsa=(RSAPublicKey)c.getPublicKey();
            update(digest,rsa.getModulus());update(digest,rsa.getPublicExponent());
        }
        digest.update((byte)Integer.parseInt(code.substring(2,4),16));
        digest.update((byte)Integer.parseInt(code.substring(4,6),16));
        byte[] result=digest.digest();
        return (result[0]&255)==Integer.parseInt(code.substring(0,2),16)?result:null;
    }
    @Override public String[] getClientAliases(String type,Principal[] issuers){return "RSA".equals(type)?new String[]{alias}:null;}
    @Override public String chooseClientAlias(String[] types,Principal[] issuers,Socket s){return alias;}
    @Override public String chooseEngineClientAlias(String[] types,Principal[] issuers,SSLEngine e){return alias;}
    @Override public X509Certificate[] getCertificateChain(String a){return alias.equals(a)?new X509Certificate[]{cert}:null;}
    @Override public PrivateKey getPrivateKey(String a){return alias.equals(a)?key:null;}
    @Override public String[] getServerAliases(String type,Principal[] issuers){return null;}
    @Override public String chooseServerAlias(String type,Principal[] issuers,Socket s){return null;}
}



