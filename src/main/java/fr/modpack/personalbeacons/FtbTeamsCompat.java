package fr.modpack.personalbeacons;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import java.util.Set;
import java.util.UUID;

final class FtbTeamsCompat {
    private FtbTeamsCompat() {
    }

    static Set<UUID> teammates(UUID owner) {
        var api = FTBTeamsAPI.api();
        if (!api.isManagerLoaded()) {
            return Set.of();
        }
        return api.getManager().getTeamForPlayerID(owner)
            .filter(Team::isPartyTeam)
            .map(Team::getMembers)
            .orElseGet(Set::of);
    }
}
