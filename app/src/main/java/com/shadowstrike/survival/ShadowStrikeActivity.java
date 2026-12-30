package com.shadowstrike.survival;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** Native Android shell and touch UI for the offline OpenGL game. */
public final class ShadowStrikeActivity extends Activity {
    private GameEngine engine;
    private GameRenderer renderer;
    private GLSurfaceView glView;
    private SoundManager soundManager;
    private FrameLayout root, lobbyLayer, matchLayer, resultLayer;
    private Panel leftPanel, rightPanel, settingsPanel, inventoryPanel;
    private TextView characterLabel, outfitLabel, weaponLabel, skinLabel, mapLabel, modeLabel;
    private TextView graphicsLabel, hudLabel, inventoryStatus, hudText, regionText, matchInfo;
    private TextView resultTitle, resultMessage;
    private LinearLayout vehicleControls;
    private Button pauseButton;
    private JoystickView joystick;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private float touchX, touchY;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        engine = new GameEngine();
        soundManager = new SoundManager(this);
        glView = new GLSurfaceView(this);
        glView.setEGLContextClientVersion(3);
        glView.setEGLConfigChooser(8, 8, 8, 8, 24, 0);
        renderer = new GameRenderer(engine, getAssets());
        glView.setRenderer(renderer);
        glView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        root = new FrameLayout(this);
        root.addView(glView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        createLobby();
        createMatch();
        createResult();
        showLobby();
        handler.post(uiTick);
    }

    private void createLobby() {
        lobbyLayer = layer();
        root.addView(lobbyLayer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        addCameraTouch(lobbyLayer, true);

        TextView title = text("SHADOW STRIKE", 25, Color.WHITE);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        FrameLayout.LayoutParams titleParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        titleParams.topMargin = dp(8);
        lobbyLayer.addView(title, titleParams);
        TextView subtitle = text("BATTLE SURVIVAL  ·  OFFLINE  ·  ORIGINAL 3D", 11, 0xff9fc7d4);
        FrameLayout.LayoutParams subtitleParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        subtitleParams.topMargin = dp(38);
        lobbyLayer.addView(subtitle, subtitleParams);

        leftPanel = panel("OPERATIVE", 242, Gravity.START | Gravity.TOP);
        leftPanel.scroll.setPadding(0, dp(58), 0, dp(64));
        lobbyLayer.addView(leftPanel.scroll);
        characterLabel = selector(leftPanel.content, "CHARACTER", direction -> engine.selectCharacter(direction));
        outfitLabel = selector(leftPanel.content, "OUTFIT", direction -> engine.selectOutfit(direction));
        addButton(leftPanel.content, "Rotate left", () -> engine.rotateLobby(-.35f));
        addButton(leftPanel.content, "Rotate right", () -> engine.rotateLobby(.35f));
        TextView hint = text("Drag the 3D view to rotate\nEvery operative and outfit is selectable.", 11, 0xffa9b8c2);
        hint.setGravity(Gravity.CENTER);
        leftPanel.content.addView(hint, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        rightPanel = panel("LOADOUT & DEPLOYMENT", 258, Gravity.END | Gravity.TOP);
        rightPanel.scroll.setPadding(0, dp(58), 0, dp(64));
        lobbyLayer.addView(rightPanel.scroll);
        weaponLabel = selector(rightPanel.content, "STARTING WEAPON", direction -> engine.selectWeaponDirect(engine.selectedWeapon + direction));
        skinLabel = selector(rightPanel.content, "WEAPON SKIN", direction -> engine.selectSkin(direction));
        mapLabel = selector(rightPanel.content, "MAP", direction -> engine.selectMap(direction));
        modeLabel = selector(rightPanel.content, "MODE", direction -> engine.selectMode(direction));
        addButton(rightPanel.content, "Inventory / equip all weapons", this::toggleInventory);
        addButton(rightPanel.content, "Graphics, sound & HUD settings", this::toggleSettings);
        inventoryPanel = panel("INVENTORY", 330, Gravity.CENTER);
        inventoryPanel.scroll.setVisibility(View.GONE);
        lobbyLayer.addView(inventoryPanel.scroll);
        inventoryStatus = text("Select a starting weapon. All 15 configurations are available offline.", 12, 0xffb8c8d0);
        inventoryPanel.content.addView(inventoryStatus, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < GameData.WEAPONS.length; i++) {
            final int index = i;
            addButton(inventoryPanel.content, "Equip  " + GameData.WEAPONS[i].name + "  ·  " + GameData.WEAPONS[i].category,
                    () -> engine.selectLoadoutWeapon(index));
        }
        settingsPanel = panel("SETTINGS", 310, Gravity.CENTER);
        settingsPanel.scroll.setVisibility(View.GONE);
        lobbyLayer.addView(settingsPanel.scroll);
        graphicsLabel = selector(settingsPanel.content, "GRAPHICS", direction -> engine.setGraphicsQuality(engine.graphicsQuality + direction));
        hudLabel = selector(settingsPanel.content, "HUD LAYOUT", direction -> engine.toggleHudLayout());
        addSlider(settingsPanel.content, "SOUND VOLUME", engine.soundVolume, value -> engine.setSoundVolume(value));
        addSlider(settingsPanel.content, "CAMERA SENSITIVITY", engine.sensitivity, value -> engine.setSensitivity(value));
        addSlider(settingsPanel.content, "HUD OPACITY", engine.hudOpacity, value -> engine.setHudOpacity(value));
        addButton(settingsPanel.content, "Reset to medium / balanced", () -> {
            engine.setGraphicsQuality(1); engine.setSoundVolume(65); engine.setSensitivity(50); engine.setHudOpacity(90);
        });

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams bottomParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        bottomParams.bottomMargin = dp(10);
        lobbyLayer.addView(bottom, bottomParams);
        Button start = button("START MATCH", 0xff2d9b78);
        start.setTextSize(16);
        start.setOnClickListener(v -> startMatch());
        bottom.addView(start, new LinearLayout.LayoutParams(dp(170), dp(46)));
        Button inventory = button("INVENTORY", 0xff394b5c);
        inventory.setOnClickListener(v -> toggleInventory());
        bottom.addView(inventory, new LinearLayout.LayoutParams(dp(120), dp(46)));
        Button settings = button("SETTINGS", 0xff394b5c);
        settings.setOnClickListener(v -> toggleSettings());
        bottom.addView(settings, new LinearLayout.LayoutParams(dp(110), dp(46)));
        Button exit = button("EXIT", 0xff633b46);
        exit.setOnClickListener(v -> finish());
        bottom.addView(exit, new LinearLayout.LayoutParams(dp(75), dp(46)));
        refreshLobby();
    }

    private void createMatch() {
        matchLayer = layer();
        root.addView(matchLayer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        matchLayer.setVisibility(View.GONE);
        addCameraTouch(matchLayer, false);
        hudText = text("", 15, Color.WHITE);
        hudText.setBackground(panelBackground(150));
        hudText.setPadding(dp(10), dp(7), dp(10), dp(7));
        FrameLayout.LayoutParams hudParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.TOP);
        hudParams.leftMargin = dp(12); hudParams.topMargin = dp(10);
        matchLayer.addView(hudText, hudParams);
        regionText = text("", 13, 0xffd5e7e9);
        regionText.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams regionParams = new FrameLayout.LayoutParams(dp(330), ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        regionParams.topMargin = dp(10);
        matchLayer.addView(regionText, regionParams);
        matchInfo = text("", 12, 0xffd5e7e9);
        FrameLayout.LayoutParams infoParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.TOP);
        infoParams.rightMargin = dp(12); infoParams.topMargin = dp(10);
        matchLayer.addView(matchInfo, infoParams);

        joystick = new JoystickView(this, (x, y) -> engine.setMoveInput(x, y));
        FrameLayout.LayoutParams joystickParams = new FrameLayout.LayoutParams(dp(142), dp(142), Gravity.START | Gravity.BOTTOM);
        joystickParams.leftMargin = dp(18); joystickParams.bottomMargin = dp(18);
        matchLayer.addView(joystick, joystickParams);

        LinearLayout movementButtons = new LinearLayout(this);
        movementButtons.setOrientation(LinearLayout.HORIZONTAL);
        FrameLayout.LayoutParams movementParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.BOTTOM);
        movementParams.leftMargin = dp(172); movementParams.bottomMargin = dp(22);
        matchLayer.addView(movementButtons, movementParams);
        addMatchButton(movementButtons, "JUMP", () -> engine.jump());
        addMatchButton(movementButtons, "CROUCH", () -> engine.toggleCrouch());
        addMatchButton(movementButtons, "VEHICLE", () -> engine.enterExitVehicle());

        LinearLayout combatButtons = new LinearLayout(this);
        combatButtons.setOrientation(LinearLayout.HORIZONTAL);
        combatButtons.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams combatParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.BOTTOM);
        combatParams.rightMargin = dp(12); combatParams.bottomMargin = dp(16);
        matchLayer.addView(combatButtons, combatParams);
        Button fire = button("FIRE", 0xffa43e3e);
        fire.setTextSize(15);
        hold(fire, held -> engine.setFireHeld(held));
        combatButtons.addView(fire, new LinearLayout.LayoutParams(dp(76), dp(66)));
        Button aim = button("AIM", 0xff3c6073);
        hold(aim, held -> engine.setAimHeld(held));
        combatButtons.addView(aim, new LinearLayout.LayoutParams(dp(58), dp(54)));
        addMatchButton(combatButtons, "RELOAD", () -> engine.reload());
        addMatchButton(combatButtons, "SWAP", () -> engine.switchWeapon());
        addMatchButton(combatButtons, "GRENADE", () -> engine.throwGrenade());

        vehicleControls = new LinearLayout(this);
        vehicleControls.setOrientation(LinearLayout.VERTICAL);
        vehicleControls.setBackground(panelBackground(175));
        vehicleControls.setPadding(dp(8), dp(8), dp(8), dp(8));
        FrameLayout.LayoutParams vehicleParams = new FrameLayout.LayoutParams(dp(170), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL);
        vehicleParams.rightMargin = dp(12);
        matchLayer.addView(vehicleControls, vehicleParams);
        addHoldMatchButton(vehicleControls, "ACCELERATE", down -> engine.setThrottle(down ? 1f : 0f));
        addHoldMatchButton(vehicleControls, "BRAKE", down -> engine.setBrake(down ? 1f : 0f));
        LinearLayout steering = new LinearLayout(this); steering.setOrientation(LinearLayout.HORIZONTAL);
        addHoldMatchButton(steering, "LEFT", down -> engine.setSteer(down ? -1f : 0f));
        addHoldMatchButton(steering, "RIGHT", down -> engine.setSteer(down ? 1f : 0f));
        vehicleControls.addView(steering, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)));
        addMatchButton(vehicleControls, "EXIT VEHICLE", () -> engine.enterExitVehicle());
        vehicleControls.setVisibility(View.GONE);

        pauseButton = button("PAUSE", 0xff394b5c);
        pauseButton.setOnClickListener(v -> engineAction(() -> engine.paused = !engine.paused));
        FrameLayout.LayoutParams pauseParams = new FrameLayout.LayoutParams(dp(82), dp(34), Gravity.CENTER | Gravity.TOP);
        pauseParams.topMargin = dp(48);
        matchLayer.addView(pauseButton, pauseParams);
        Button leave = button("LOBBY", 0xff633b46);
        leave.setOnClickListener(v -> returnToLobby());
        FrameLayout.LayoutParams leaveParams = new FrameLayout.LayoutParams(dp(82), dp(34), Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        leaveParams.topMargin = dp(84);
        matchLayer.addView(leave, leaveParams);
    }

    private void createResult() {
        resultLayer = layer();
        resultLayer.setBackgroundColor(0xb0070b12);
        resultLayer.setVisibility(View.GONE);
        root.addView(resultLayer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setBackground(panelBackground(225));
        card.setPadding(dp(28), dp(22), dp(28), dp(22));
        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(dp(430), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        resultLayer.addView(card, cardParams);
        resultTitle = text("MATCH COMPLETE", 28, Color.WHITE);
        resultTitle.setGravity(Gravity.CENTER);
        card.addView(resultTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        resultMessage = text("", 15, 0xffc1d2d8);
        resultMessage.setGravity(Gravity.CENTER);
        card.addView(resultMessage, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(70)));
        Button rematch = button("REMATCH", 0xff2d9b78);
        rematch.setOnClickListener(v -> startMatch());
        card.addView(rematch, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        Button lobby = button("RETURN TO LOBBY", 0xff394b5c);
        lobby.setOnClickListener(v -> returnToLobby());
        card.addView(lobby, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
    }

    private void addCameraTouch(FrameLayout layer, boolean lobby) {
        View touch = new View(this);
        touch.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        touch.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                touchX = event.getX(); touchY = event.getY();
            } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                float dx = event.getX() - touchX, dy = event.getY() - touchY;
                touchX = event.getX(); touchY = event.getY();
                final float fdx = dx, fdy = dy;
                glView.queueEvent(() -> engine.look(fdx, lobby ? 0 : fdy));
            }
            return true;
        });
        layer.addView(touch);
    }

    private Panel panel(String title, int width, int gravity) {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(panelBackground(190));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(width), ViewGroup.LayoutParams.MATCH_PARENT, gravity);
        if (gravity == Gravity.CENTER) {
            params.height = dp(300);
            params.width = dp(width);
        }
        scroll.setLayoutParams(params);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(10), dp(12), dp(12));
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView heading = text(title, 14, 0xff8ed6d0);
        heading.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        content.addView(heading, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));
        return new Panel(scroll, content);
    }

    private TextView selector(LinearLayout parent, String title, Direction direction) {
        TextView heading = text(title, 10, 0xff91a8b5);
        parent.addView(heading, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(20)));
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        Button previous = button("‹", 0xff354554); previous.setTextSize(20);
        previous.setOnClickListener(v -> engineAction(() -> direction.change(-1)));
        row.addView(previous, new LinearLayout.LayoutParams(dp(36), dp(34)));
        TextView value = text("", 12, Color.WHITE); value.setGravity(Gravity.CENTER);
        row.addView(value, new LinearLayout.LayoutParams(0, dp(34), 1f));
        Button next = button("›", 0xff354554); next.setTextSize(20);
        next.setOnClickListener(v -> engineAction(() -> direction.change(1)));
        row.addView(next, new LinearLayout.LayoutParams(dp(36), dp(34)));
        parent.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)));
        return value;
    }

    private void addSlider(LinearLayout parent, String title, int progress, ValueChange change) {
        TextView label = text(title + ": " + progress, 10, 0xff91a8b5);
        parent.addView(label, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(20)));
        SeekBar bar = new SeekBar(this);
        bar.setMax(100); bar.setProgress(progress);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int value, boolean fromUser) {
                label.setText(title + ": " + value);
                if (fromUser) engineAction(() -> change.changed(value));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        parent.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));
    }

    private void addButton(LinearLayout parent, String title, Runnable action) {
        Button button = button(title, 0xff354b5c);
        button.setTextSize(11);
        button.setOnClickListener(v -> engineAction(action));
        parent.addView(button, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)));
    }

    private void addMatchButton(LinearLayout parent, String title, Runnable action) {
        Button button = button(title, 0xff354b5c);
        button.setTextSize(10);
        button.setOnClickListener(v -> engineAction(action));
        LinearLayout.LayoutParams params = parent.getOrientation() == LinearLayout.VERTICAL
                ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42))
                : new LinearLayout.LayoutParams(dp(62), dp(42));
        parent.addView(button, params);
    }

    private void addHoldMatchButton(LinearLayout parent, String title, HoldChange change) {
        Button button = button(title, 0xff354b5c); button.setTextSize(10);
        hold(button, down -> engineAction(() -> change.changed(down)));
        LinearLayout.LayoutParams params = parent.getOrientation() == LinearLayout.VERTICAL
                ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38))
                : new LinearLayout.LayoutParams(0, dp(38), 1f);
        parent.addView(button, params);
    }

    private Button button(String title, int color) {
        Button button = new Button(this);
        button.setText(title); button.setTextColor(Color.WHITE); button.setTextSize(12);
        button.setBackground(rounded(color, 8));
        button.setMinHeight(0); button.setMinWidth(0);
        button.setPadding(dp(4), 0, dp(4), 0);
        return button;
    }

    private void hold(Button button, HoldChange change) {
        button.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) change.changed(true);
            else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) change.changed(false);
            return true;
        });
    }

    private void engineAction(Runnable action) {
        glView.queueEvent(() -> {
            action.run();
            soundManager.setVolume(engine.soundVolume);
            runOnUiThread(this::refreshAll);
        });
    }

    private void startMatch() {
        engineAction(() -> engine.startMatch());
        runOnUiThread(() -> {
            lobbyLayer.setVisibility(View.GONE); resultLayer.setVisibility(View.GONE); matchLayer.setVisibility(View.VISIBLE);
            refreshMatch();
        });
    }
    private void returnToLobby() {
        engineAction(engine::returnToLobby);
        runOnUiThread(this::showLobby);
    }
    private void showLobby() {
        lobbyLayer.setVisibility(View.VISIBLE); matchLayer.setVisibility(View.GONE); resultLayer.setVisibility(View.GONE);
        inventoryPanel.scroll.setVisibility(View.GONE); settingsPanel.scroll.setVisibility(View.GONE);
        refreshLobby();
    }
    private void showResult() {
        matchLayer.setVisibility(View.GONE); lobbyLayer.setVisibility(View.GONE); resultLayer.setVisibility(View.VISIBLE);
        resultTitle.setText(engine.resultWin ? "VICTORY · SURVIVOR" : "ELIMINATED");
        resultTitle.setTextColor(engine.resultWin ? 0xff73e2b0 : 0xffff8b82);
        resultMessage.setText(engine.resultMessage + "\nEliminations: " + engine.kills + "  ·  Time: " + (int) engine.matchTime + "s");
    }
    private void toggleInventory() {
        settingsPanel.scroll.setVisibility(View.GONE);
        inventoryPanel.scroll.setVisibility(inventoryPanel.scroll.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
    }
    private void toggleSettings() {
        inventoryPanel.scroll.setVisibility(View.GONE);
        settingsPanel.scroll.setVisibility(settingsPanel.scroll.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
    }

    private void refreshAll() { if (engine.screen == GameEngine.Screen.LOBBY) refreshLobby(); else refreshMatch(); }
    private void refreshLobby() {
        if (characterLabel == null) return;
        GameData.CharacterSpec character = GameData.CHARACTERS[engine.selectedCharacter];
        characterLabel.setText((engine.selectedCharacter + 1) + "/12  " + character.name + " · " + character.gender);
        outfitLabel.setText(GameData.OUTFITS[engine.selectedOutfit]);
        weaponLabel.setText(GameData.WEAPONS[engine.selectedWeapon].name);
        skinLabel.setText(GameData.WEAPON_SKINS[engine.selectedSkin]);
        mapLabel.setText(GameData.MAPS[engine.selectedMap]);
        modeLabel.setText(GameData.MODES[engine.selectedMode]);
        graphicsLabel.setText(new String[]{"LOW · fast", "MEDIUM · shadows", "HIGH · ultra"}[engine.graphicsQuality]);
        hudLabel.setText(engine.compactHud ? "COMPACT" : "CLASSIC");
        inventoryStatus.setText("Equipped: " + GameData.WEAPONS[engine.selectedWeapon].name + "  ·  " + GameData.WEAPONS[engine.selectedWeapon].category);
    }
    private void refreshMatch() {
        if (hudText == null || engine.screen == GameEngine.Screen.LOBBY) return;
        GameEngine.WeaponState state = engine.currentWeaponState();
        String weapon = state == null ? "NO WEAPON" : GameData.WEAPONS[state.weaponIndex].name;
        String ammo = state == null ? "--" : state.magazine + " / " + state.reserve;
        hudText.setText((engine.compactHud ? "HP " : "HEALTH  ") + (int) engine.player.health + "   " +
                (engine.compactHud ? "AMMO " : "AMMO  ") + ammo + "\n" + weapon + "  ·  GRENADES " + engine.player.grenades);
        hudText.setAlpha(engine.hudOpacity / 100f);
        regionText.setText(engine.lastRegion + "  ·  " + (engine.isNight() ? "NIGHT" : "DAY") +
                (engine.rainAmount() > 0 ? "  ·  RAIN" : ""));
        String vehicleInfo = engine.player.inVehicle && engine.player.vehicle != null
                ? "\nVEHICLE  " + engine.player.vehicle.spec().name + "  ·  HP " + (int) engine.player.vehicle.health : "";
        matchInfo.setText("OPPONENTS  " + engine.aliveEnemies() + "/30\nKILLS  " + engine.kills + "  ·  " + (int) engine.matchTime + "s" + vehicleInfo);
        vehicleControls.setVisibility(engine.player.inVehicle ? View.VISIBLE : View.GONE);
        pauseButton.setText(engine.paused ? "RESUME" : "PAUSE");
    }

    private final Runnable uiTick = new Runnable() {
        @Override public void run() {
            String sound = engine.consumeSound();
            if (!sound.isEmpty()) soundManager.play(sound);
            if (engine.screen == GameEngine.Screen.MATCH) refreshMatch();
            else if (engine.screen == GameEngine.Screen.RESULT) showResult();
            handler.postDelayed(this, 140);
        }
    };

    @Override protected void onResume() {
        super.onResume(); glView.onResume(); handler.removeCallbacks(uiTick); handler.post(uiTick);
    }
    @Override protected void onPause() {
        handler.removeCallbacks(uiTick); glView.onPause(); super.onPause();
    }
    @Override protected void onDestroy() {
        handler.removeCallbacks(uiTick); soundManager.release(); super.onDestroy();
    }
    @Override public void onBackPressed() {
        if (engine.screen == GameEngine.Screen.LOBBY) finish();
        else returnToLobby();
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(color); return view;
    }
    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color); drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), 0xff6f8792); return drawable;
    }
    private GradientDrawable panelBackground(int alpha) {
        GradientDrawable drawable = new GradientDrawable(); drawable.setColor(Color.argb(alpha, 9, 16, 25));
        drawable.setCornerRadius(dp(10)); drawable.setStroke(dp(1), 0xff344b58); return drawable;
    }
    private FrameLayout layer() { return new FrameLayout(this); }

    private static final class Panel {
        final ScrollView scroll; final LinearLayout content;
        Panel(ScrollView scroll, LinearLayout content) { this.scroll = scroll; this.content = content; }
    }
    private interface Direction { void change(int direction); }
    private interface ValueChange { void changed(int value); }
    private interface HoldChange { void changed(boolean down); }

    private static final class JoystickView extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final MoveListener listener;
        private float knobX, knobY;
        JoystickView(android.content.Context context, MoveListener listener) {
            super(context); this.listener = listener; setWillNotDraw(false);
        }
        @Override protected void onDraw(android.graphics.Canvas canvas) {
            float radius = Math.min(getWidth(), getHeight()) * .42f;
            paint.setStyle(android.graphics.Paint.Style.STROKE); paint.setStrokeWidth(4); paint.setColor(0x8099b5c2);
            canvas.drawCircle(getWidth() / 2f, getHeight() / 2f, radius, paint);
            paint.setStyle(android.graphics.Paint.Style.FILL); paint.setColor(0x6638495a);
            canvas.drawCircle(getWidth() / 2f + knobX, getHeight() / 2f + knobY, radius * .38f, paint);
        }
        @Override public boolean onTouchEvent(MotionEvent event) {
            float radius = Math.min(getWidth(), getHeight()) * .36f;
            if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                knobX = 0; knobY = 0; listener.changed(0, 0);
            } else {
                knobX = event.getX() - getWidth() / 2f; knobY = event.getY() - getHeight() / 2f;
                float length = (float) Math.sqrt(knobX * knobX + knobY * knobY);
                if (length > radius) { knobX = knobX / length * radius; knobY = knobY / length * radius; }
                listener.changed(knobX / radius, -knobY / radius);
            }
            invalidate(); return true;
        }
        private interface MoveListener { void changed(float x, float y); }
    }
}
