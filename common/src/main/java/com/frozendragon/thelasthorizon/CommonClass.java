package com.frozendragon.thelasthorizon;

public final class CommonClass {
    private CommonClass() {}

    public static void init() {
        Constants.LOG.info("{} initialized", Constants.MOD_NAME);
    }
}
