package io.wotori.family;

/** Resolve one child's gesture. A failed provider never falls back to another one. */
final class CallPlan {
    enum Provider { SIM, TELEGRAM }
    enum Mode { AUDIO, VIDEO }
    final Provider provider;
    final Mode mode;
    final String number;
    final boolean live;

    CallPlan(Mode mode, String number, Provider audio, boolean voiceOn, boolean videoOn, boolean kiosk) {
        this.mode=mode;
        this.number=number;
        provider=mode==Mode.VIDEO ? Provider.TELEGRAM : audio;
        live=!kiosk && valid(number) && (mode==Mode.VIDEO ? videoOn : voiceOn);
    }

    static boolean valid(String number) {
        return number!=null && number.matches("[+][1-9][0-9]{6,14}");
    }

    String telegramUri() {
        if (!live || provider!=Provider.TELEGRAM) throw new IllegalStateException();
        // Only digits can pass valid(). Telegram looks up the phone in the current user's contacts.
        return "tg://call?phone="+number.substring(1)+"&format="+(mode==Mode.VIDEO?"video":"audio");
    }
}
