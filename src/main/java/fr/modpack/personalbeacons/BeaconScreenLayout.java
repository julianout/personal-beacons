package fr.modpack.personalbeacons;

record BeaconScreenLayout(int x, int y, int width, int height) {
    static final int ROW_HEIGHT = 18;

    static BeaconScreenLayout fit(int screenWidth, int screenHeight) {
        int width = Math.min(screenWidth - 10, Math.clamp(screenWidth * 82 / 100, 310, 450));
        int height = Math.min(screenHeight - 10, Math.clamp(screenHeight * 82 / 100, 216, 286));
        return new BeaconScreenLayout((screenWidth - width) / 2, (screenHeight - height) / 2, width, height);
    }

    int right() { return x + width; }
    int bottom() { return y + height; }
    int leftPanel() { return x + 7; }
    int split() { return right() - 194; }
    int rightPanel() { return split() + 3; }
    int insideRight() { return right() - 7; }
    int panelTop() { return y + 29; }
    int panelBottom() { return inventoryTop() - 13; }
    int viewX() { return leftPanel() + 3; }
    int viewY() { return panelTop() + 18; }
    int viewWidth() { return split() - viewX() - 6; }
    int viewHeight() { return bottom() - viewY() - (viewWidth() < 160 ? 26 : 17); }
    int addLeft() { return rightPanel() + 4; }
    int addTop() { return panelTop() + 20; }
    int addRight() { return insideRight() - 14; }
    int addBottom() { return addTop() + 25; }
    int rowsTop() { return addBottom() + 4; }
    int rowCount() { return Math.max(0, (panelBottom() - 4 - rowsTop()) / ROW_HEIGHT); }
    int inventoryLeft() { return addLeft() + 1; }
    int inventoryTop() { return bottom() - 80; }

    boolean overModel(double mouseX, double mouseY) {
        return contains(mouseX, mouseY, viewX(), viewY(), viewX() + viewWidth(), viewY() + viewHeight());
    }

    boolean overInsert(double mouseX, double mouseY) {
        return contains(mouseX, mouseY, addLeft(), addTop(), addRight(), addBottom());
    }

    boolean overRows(double mouseX, double mouseY) {
        return contains(mouseX, mouseY, addLeft(), rowsTop(), addRight(), rowsTop() + rowCount() * ROW_HEIGHT);
    }

    private static boolean contains(double x, double y, int left, int top, int right, int bottom) {
        return x >= left && x < right && y >= top && y < bottom;
    }
}
