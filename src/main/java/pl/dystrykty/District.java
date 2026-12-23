package pl.dystrykty;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public final class District {

    public final String id; // male litery
    public String name; // jak wpisal tworca
    public UUID leader;
    public final Set<UUID> members = new LinkedHashSet<>();
    public String color = "bialy";
    public boolean open = true;
    public int maxOverride = 0; // 0 = domyslny z configu

    public District(String name, UUID leader) {
        this.id = name.toLowerCase();
        this.name = name;
        this.leader = leader;
        this.members.add(leader);
    }
}
