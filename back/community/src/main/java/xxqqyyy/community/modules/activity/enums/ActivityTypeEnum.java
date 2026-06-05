package xxqqyyy.community.modules.activity.enums;

import lombok.Getter;

/**
 * Activity publisher type.
 */
@Getter
public enum ActivityTypeEnum {
    STREET_COMMUNITY("STREET_COMMUNITY", "Street/community activity"),
    PROPERTY("PROPERTY", "Property activity");

    private final String code;
    private final String desc;

    ActivityTypeEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static boolean valid(String code) {
        for (ActivityTypeEnum item : values()) {
            if (item.code.equalsIgnoreCase(code)) {
                return true;
            }
        }
        return false;
    }
}
