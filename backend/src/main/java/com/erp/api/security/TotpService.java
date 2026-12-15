package com.erp.api.security;

import dev.samstevens.totp.code.CodeGenerator;
import dev.samstevens.totp.code.CodeVerifier;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.DefaultCodeVerifier;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import dev.samstevens.totp.secret.SecretGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

@Service
public class TotpService {
    private static final SecureRandom RNG = new SecureRandom();
    private final SecretGenerator secretGen = new DefaultSecretGenerator(20);
    private final CodeGenerator codeGen = new DefaultCodeGenerator();
    private final CodeVerifier verifier = new DefaultCodeVerifier(codeGen, new SystemTimeProvider());

    public String generateSecret() {
        return secretGen.generate();
    }

    public boolean verify(String secret, String code) {
        if (secret == null || code == null) return false;
        String clean = code.replaceAll("\\s+", "");
        return verifier.isValidCode(secret, clean);
    }

    public List<String> generateRecoveryCodes(int count) {
        List<String> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(String.format("%05d-%05d", RNG.nextInt(100000), RNG.nextInt(100000)));
        }
        return list;
    }
}
