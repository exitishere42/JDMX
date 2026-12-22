# How-To Recipes

Practical, step-by-step recipes for common extensions in **jdmx**.

---

## Recipe 1: Add a Button to the UI

### 1. Create and style the button

```java
Button btnQuickMute = new Button();
btnQuickMute.getStyleClass().add("timeline-btn");
btnQuickMute.setGraphic(new LucideIcon(LucideIcon.VOLUME_X, 16, Color.web("#EF4444")));
btnQuickMute.setTooltip(new Tooltip("Mute all tracks"));
```

### 2. Delegate the action to a service

```java
btnQuickMute.setOnAction(e -> timelineService.muteAllTracks());
```

### 3. Implement logic in the service

```java
public void muteAllTracks() {
    for (TimelineTrack track : tracks) {
        track.setMuted(true);
    }
    notifyChange();
}
```

---

## Recipe 2: Register a Global Keyboard Shortcut

Always ignore shortcuts while the user is typing inside a text field:

```java
scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
    Node focusOwner = scene.getFocusOwner();
    if (focusOwner instanceof TextInputControl) {
        return;
    }

    if (e.getCode() == KeyCode.B) {
        dmxService.toggleBlackout();
        e.consume();
    }
});
```

---

## Recipe 3: Write a JUnit 5 Unit Test (TDD)

Add tests in `src/test/java/de/exit/jdmx/service/TimelineServiceTest.java`:

```java
@Test
@DisplayName("Should mute all tracks at once")
void shouldMuteAllTracks() {
    TimelineService service = new TimelineService();
    service.addTrack("Track 2");

    service.muteAllTracks();

    assertTrue(service.getTracks().stream().allMatch(TimelineTrack::isMuted));
}
```
