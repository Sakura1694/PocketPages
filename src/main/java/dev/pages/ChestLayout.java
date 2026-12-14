package dev.pages;

record ChestLayout(int x, int y, int width, boolean top, int edge) {
    static ChestLayout at(int left, int top, boolean open) {
        int rail = left - 19;
        if (open && left < 120) {
            if (top >= 17) return new ChestLayout(left - 18, top - 17, 26, true, rail);
            return new ChestLayout(rail, top + 5, 18, false, rail);
        }
        return new ChestLayout(left - 60, top + 5, 39, false, left - 60);
    }

    static int unit(int edge, int height, int rows) {
        return Math.max(1, Math.min(18, Math.min((edge - 10) / 9, (height - 24) / rows)));
    }
}
