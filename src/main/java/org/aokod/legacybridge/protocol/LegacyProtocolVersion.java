package org.aokod.legacybridge.protocol;

public final class LegacyProtocolVersion {

    public static final int R1_6_4 = 78;
    public static final int R1_6_2 = 74;
    public static final int R1_6_1 = 73;
    public static final int R1_5_2 = 61;
    public static final int R1_5_1 = 60;
    public static final int R1_4_7 = 51;
    public static final int R1_4_5 = 49;
    public static final int R1_4_2 = 47;
    public static final int R1_3_2 = 39;
    public static final int R1_2_5 = 29;
    public static final int R1_2_3 = 28;
    public static final int R1_1 = 23;
    public static final int R1_0 = 22;
    public static final int B1_8 = 17;
    public static final int B1_7 = 14;
    public static final int B1_6 = 13;
    public static final int B1_5 = 11;
    public static final int B1_4 = 10;
    public static final int B1_3 = 9;
    public static final int B1_2 = 8;
    public static final int B1_1 = 7;
    static final String B1_1_02_NAME = "Beta 1.1_02";

    public static final int MODERN = 5;
    public static final String MODERN_NAME = "1.7.10";

    private LegacyProtocolVersion() {
    }

    public static boolean isSupported(int protocol) {
        return protocol == R1_6_4 || protocol == R1_6_2 || protocol == R1_6_1 || protocol == R1_5_2
            || protocol == R1_5_1 || protocol == R1_4_7 || protocol == R1_4_5 || protocol == R1_4_2
            || protocol == R1_3_2 || protocol == R1_2_5 || protocol == R1_2_3
            || protocol == R1_1 || protocol == R1_0 || protocol == B1_8 || protocol == B1_7
            || protocol == B1_6 || protocol == B1_5 || protocol == B1_4 || protocol == B1_3
            || protocol == B1_2 || protocol == B1_1;
    }

    public static String name(int protocol) {
        return switch (protocol) {
            case R1_6_4 -> "1.6.4";
            case R1_6_2 -> "1.6.2";
            case R1_6_1 -> "1.6.1";
            case R1_5_2 -> "1.5.2";
            case R1_5_1 -> "1.5/1.5.1";
            case R1_4_7 -> "1.4.6/1.4.7";
            case R1_4_5 -> "1.4.4/1.4.5";
            case R1_4_2 -> "1.4.2";
            case R1_3_2 -> "1.3.1/1.3.2";
            case R1_2_5 -> "1.2.4/1.2.5";
            case R1_2_3 -> "1.2.1-1.2.3";
            case R1_1 -> "1.1";
            case R1_0 -> "1.0";
            case B1_8 -> "Beta 1.8/1.8.1";
            case B1_7 -> "Beta 1.7-1.7.3";
            case B1_6 -> "Beta 1.6-1.6.6";
            case B1_5 -> "Beta 1.5/1.5_01";
            case B1_4 -> "Beta 1.4/1.4_01";
            case B1_3 -> "Beta 1.3/1.3_01";
            case B1_2 -> "Beta 1.2-1.2_02";
            case B1_1 -> "Beta 1.0-1.1_01";
            case 1, 2, 3, 4, 5, 6 -> "Alpha";
            default -> "legacy protocol " + protocol;
        };
    }
}
