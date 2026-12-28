package uz.classguard.device.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.ReportSource;
import uz.classguard.platform.api.ServerText;

/**
 * Report "Entries and exits" (map 22.4): per room and per day of the period, the entries and exits the room devices
 * counted, in the organization's time zone. {@code device.read}; a limited reader (D-186) sees only reached rooms.
 * Counts only, never people (D-276).
 */
final class RoomCountsReport implements ReportSource {

    private final RoomSensors sensors;

    RoomCountsReport(RoomSensors sensors) {
        this.sensors = sensors;
    }

    @Override
    public String id() {
        return "room-entries";
    }

    @Override
    public String title() {
        return ServerText.key("Entries and exits");
    }

    @Override
    public String description() {
        return ServerText.key("Entries and exits per room and day of the period, as the room devices counted them.");
    }

    @Override
    public String permission() {
        return "device.read";
    }

    @Override
    public boolean periodic() {
        return true;
    }

    @Override
    public List<Section> build(ConsolePrincipal reader, Instant from, Instant to, String language) {
        if (from == null || to == null || !from.isBefore(to)) {
            throw new IllegalArgumentException("room entries report: a period is needed");
        }
        RoomSensors.Counts c = sensors.counts(reader, from, to);
        List<List<String>> rooms = new ArrayList<>();
        for (RoomSensors.RoomCount r : c.byRoom()) {
            rooms.add(List.of(r.roomName(), r.branchName(), Long.toString(r.entries()), Long.toString(r.exits())));
        }
        List<List<String>> days = new ArrayList<>();
        for (RoomSensors.DayCount d : c.byDay()) {
            days.add(List.of(d.day(), Long.toString(d.entries()), Long.toString(d.exits())));
        }
        String entries = ServerText.of(language, "Entries");
        String exits = ServerText.of(language, "Exits");
        return List.of(new Section(ServerText.of(language, "By room"), List.of(ServerText.of(language, "Room"),
                ServerText.of(language, "Branch"), entries, exits), rooms),
                new Section(ServerText.of(language, "By day"), List.of(ServerText.of(language, "Day"), entries, exits),
                        days));
    }
}
