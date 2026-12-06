package br.asthen.essentials.core;

import java.util.List;
import java.util.Locale;

/** Everything a rank can allow. Some are server permissions, some are handled by the plugin itself. */
public enum Powers {
    PAINEL("Painel admin", "Vara/painel admin, /kick, /ban, /mute, clãs e homes dos jogadores.", List.of("asthenessentials.admin")),
    TELEPORT("Teleporte", "Usar /tp para ir até jogadores e coordenadas.", List.of("minecraft.command.teleport")),
    GIVE("Dar itens", "Usar /give.", List.of("minecraft.command.give")),
    TIME_WEATHER("Tempo e clima", "Usar /time e /weather.", List.of("minecraft.command.time", "minecraft.command.weather")),
    FLY("Voar", "Pode voar no modo sobrevivência.", List.of()),
    NO_TP_DELAY("Teleporte instantâneo", "Homes e /tpa sem espera nem recarga.", List.of()),
    INVULNERABLE("Invulnerável", "Não toma dano de nenhum tipo (queda, monstro, jogador, fogo, void).", List.of()),
    ANY_WORLD("Menu em qualquer mundo", "Usa menu, homes e /tpa fora da sobrevivência.", List.of());

    private final String label;
    private final String description;
    private final List<String> nodes;

    Powers(String label, String description, List<String> nodes) {
        this.label = label;
        this.description = description;
        this.nodes = nodes;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    /** Server permission nodes this power grants. */
    public List<String> nodes() {
        return nodes;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Powers byId(String s) {
        if (s == null) return null;
        for (Powers p : values()) if (p.id().equalsIgnoreCase(s.trim())) return p;
        return null;
    }
}
