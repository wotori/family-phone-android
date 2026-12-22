package io.wotori.family;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.spec.GCMParameterSpec;

final class Vault {
    private final String alias;
    private final SharedPreferences prefs;
    private final String prefix;

    Vault(SharedPreferences prefs,String prefix,String alias){
        this.prefs=prefs;
        this.prefix=prefix;
        this.alias=alias;
    }

    private Cipher cipher(byte[] iv) throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(iv==null && !store.containsAlias(alias)){
            KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            gen.generateKey();
        }
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        if(iv==null)c.init(Cipher.ENCRYPT_MODE,store.getKey(alias,null));
        else c.init(Cipher.DECRYPT_MODE,store.getKey(alias,null),new GCMParameterSpec(128,iv));
        return c;
    }

    void store(SharedPreferences.Editor editor,String context,String secret) throws Exception {
        Cipher c=cipher(null);
        c.updateAAD(context.getBytes(StandardCharsets.UTF_8));
        byte[] blob=c.doFinal(secret.getBytes(StandardCharsets.UTF_8));
        editor.putString(prefix+"token",Base64.encodeToString(blob,Base64.NO_WRAP))
                .putString(prefix+"iv",Base64.encodeToString(c.getIV(),Base64.NO_WRAP));
    }

    String read(String context) throws Exception {
        Cipher c=cipher(Base64.decode(prefs.getString(prefix+"iv",""),Base64.NO_WRAP));
        c.updateAAD(context.getBytes(StandardCharsets.UTF_8));
        byte[] bytes=c.doFinal(Base64.decode(prefs.getString(prefix+"token",""),Base64.NO_WRAP));
        return new String(bytes,StandardCharsets.UTF_8);
    }

    void clear(SharedPreferences.Editor editor){
        editor.remove(prefix+"token").remove(prefix+"iv");
    }
}
