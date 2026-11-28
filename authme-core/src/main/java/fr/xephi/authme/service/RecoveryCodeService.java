package fr.xephi.authme.service;

import fr.xephi.authme.initialization.HasCleanup;
import fr.xephi.authme.initialization.SettingsDependent;
import fr.xephi.authme.security.HashUtils;
import fr.xephi.authme.settings.Settings;
import fr.xephi.authme.settings.properties.SecuritySettings;
import fr.xephi.authme.util.RandomStringUtils;
import fr.xephi.authme.util.expiring.ExpiringMap;
import fr.xephi.authme.util.expiring.TimedCounter;

import javax.inject.Inject;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Manager for recovery codes.
 * Hardened with case-normalized keys, constant-time comparison, and strict attempt exhaustion.
 */
public class RecoveryCodeService implements SettingsDependent, HasCleanup {

    private final ExpiringMap<String, String> recoveryCodes;
    private final TimedCounter<String> playerTries;
    private int recoveryCodeLength;
    private int recoveryCodeExpiration;
    private int recoveryCodeMaxTries;

    @Inject
    RecoveryCodeService(Settings settings) {
        recoveryCodeLength = settings.getProperty(SecuritySettings.RECOVERY_CODE_LENGTH);
        recoveryCodeExpiration = settings.getProperty(SecuritySettings.RECOVERY_CODE_HOURS_VALID);
        recoveryCodeMaxTries = settings.getProperty(SecuritySettings.RECOVERY_CODE_MAX_TRIES);
        recoveryCodes = new ExpiringMap<>(recoveryCodeExpiration, TimeUnit.HOURS);
        playerTries = new TimedCounter<>(recoveryCodeExpiration, TimeUnit.HOURS);
    }

    public boolean isRecoveryCodeNeeded() {
        return recoveryCodeLength > 0 && recoveryCodeExpiration > 0;
    }

    public String generateCode(String player) {
        String key = normalize(player);
        String code = RandomStringUtils.generateHex(recoveryCodeLength);
        playerTries.put(key, recoveryCodeMaxTries);
        recoveryCodes.put(key, code);
        return code;
    }

    public boolean isCodeValid(String player, String code) {
        String key = normalize(player);
        if (!hasTriesLeft(key)) {
            removeCode(key);
            return false;
        }
        String storedCode = recoveryCodes.get(key);
        playerTries.decrement(key);
        boolean valid = storedCode != null && code != null && HashUtils.isEqual(storedCode, code);
        if (!valid && !hasTriesLeft(key)) {
            removeCode(key);
        }
        return valid;
    }

    public boolean hasTriesLeft(String player) {
        return playerTries.get(normalize(player)) > 0;
    }

    public int getTriesLeft(String player) {
        return playerTries.get(normalize(player));
    }

    public void removeCode(String player) {
        String key = normalize(player);
        recoveryCodes.remove(key);
        playerTries.remove(key);
    }

    @Override
    public void reload(Settings settings) {
        recoveryCodeLength = settings.getProperty(SecuritySettings.RECOVERY_CODE_LENGTH);
        recoveryCodeExpiration = settings.getProperty(SecuritySettings.RECOVERY_CODE_HOURS_VALID);
        recoveryCodeMaxTries = settings.getProperty(SecuritySettings.RECOVERY_CODE_MAX_TRIES);
        recoveryCodes.setExpiration(recoveryCodeExpiration, TimeUnit.HOURS);
    }

    @Override
    public void performCleanup() {
        recoveryCodes.removeExpiredEntries();
        playerTries.removeExpiredEntries();
    }

    private static String normalize(String player) {
        return player == null ? "" : player.toLowerCase(Locale.ROOT);
    }
}
