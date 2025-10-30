// DbContextHolder.java
package org.example.druid;

public class DbContextHolder {
    private static final ThreadLocal<String> CONTEXT_HOLDER = new ThreadLocal<>();

    public static void setDbType(DBTypeEnum dbTypeEnum) {
        CONTEXT_HOLDER.set(dbTypeEnum == null ? DBTypeEnum.MASTER.getValue() : dbTypeEnum.getValue());
    }

    public static String getDbType() {
        String v = CONTEXT_HOLDER.get();
        return (v == null || v.isEmpty()) ? DBTypeEnum.MASTER.getValue() : v; // ★ 默认 master
    }

    public static void clearDbType() {
        CONTEXT_HOLDER.remove();
    }
}
