package io.github.kevenone.feishuledger;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Arrays;

import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Only authenticated ciphertext is stored. The encryption key never leaves Android Keystore. */
final class LedgerStore {
    private static final String NAME = "ledger";
    private static final String SLOT = "config_v1";
    private static final String ALIAS = "screenshot-ledger-config-v1";
    private final SharedPreferences prefs;

    LedgerStore(Context ctx) {
        prefs = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    private static KeyStore vault() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        return store;
    }

    private static SecretKey key(boolean create) throws GeneralSecurityException, IOException {
        KeyStore store = vault();
        if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
        if (!create) throw new KeyStoreException();
        KeyGenerator gen =
                KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gen.init(
                new KeyGenParameterSpec.Builder(
                                ALIAS,
                                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build());
        return gen.generateKey();
    }

    LedgerConfig read() throws Exception {
        String data = prefs.getString(SLOT, null);
        if (data == null) return null;
        byte[] payload = Base64.decode(data, Base64.NO_WRAP);
        if (payload.length <= 28) throw new IOException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, payload, 0, 12));
        byte[] plain = cipher.doFinal(payload, 12, payload.length - 12);
        try {
            JSONObject json = new JSONObject(new String(plain, StandardCharsets.UTF_8));
            return LedgerConfig.from(
                    json.getString("key"), json.getString("name"), json.getString("url"));
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }

    void write(LedgerConfig cfg) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        byte[] iv = cipher.getIV();
        if (iv.length != 12) throw new IOException();
        byte[] plain =
                new JSONObject()
                        .put("key", cfg.token)
                        .put("name", cfg.member)
                        .put("url", cfg.url)
                        .toString()
                        .getBytes(StandardCharsets.UTF_8);
        byte[] enc;
        try {
            enc = cipher.doFinal(plain);
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
        byte[] data = Arrays.copyOf(iv, iv.length + enc.length);
        System.arraycopy(enc, 0, data, iv.length, enc.length);
        if (!prefs.edit().putString(SLOT, Base64.encodeToString(data, Base64.NO_WRAP)).commit())
            throw new IOException();
    }

    void clear() throws Exception {
        if (!prefs.edit().remove(SLOT).commit()) throw new IOException();
        KeyStore store = vault();
        if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS);
    }
}
