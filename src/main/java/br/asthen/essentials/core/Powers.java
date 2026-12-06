package br.asthen.essentials.core;

import java.util.List;
import java.util.Locale;

/**
 * Everything a rank can allow (or, for the safety ones, enforce). Some are server permissions, some are handled
 * by the plugin itself. Owners get every power except the ones with ownerDefault = false (they would only hold
 * the owners back).
 */
public enum Powers {
    PAINEL("Painel admin", "Vara/painel admin, /kick, /ban, /mute, clãs e homes dos jogadores.", List.of("asthenessentials.admin"), true),
    TELEPORT("Teleporte", "Usar /tp para ir até jogadores e coordenadas.", List.of("minecraft.command.teleport"), true),
    GIVE("Dar itens", "Usar /give.", List.of("minecraft.command.give"), true),
    TIME_WEATHER("Tempo e clima", "Usar /time e /weather.", List.of("minecraft.command.time", "minecraft.command.weather"), true),
    FLY("Voar", "Pode voar no modo sobrevivência.", List.of(), true),
    NO_TP_DELAY("Teleporte instantâneo", "Homes e /tpa sem espera nem recarga.", List.of(), true),
    ANY_WORLD("Menu em qualquer mundo", "Usa menu, homes e /tpa fora da sobrevivência.", List.of(), true),
    INVULNERABLE("Invulnerável", "Não toma dano nem morre (queda, monstros, jogadores, fogo, void, /kill) e não perde fome.", List.of(), false),
    NO_ITEMS("Sem itens (anti-corrupção)", "NÃO pode dropar, pegar do chão, abrir baús/ender chest/mochilas/comércio, nem pegar itens de jogadores pelo painel.", List.of(), false),
    KEEP_ROD("Vara fixa", "A vara do Painel Admin é entregue sozinha, fica sempre no inventário e não sai (não dropa, não vai para baú).", List.of(), false);

    private final String label;
    private final String description;
    private final List<String> nodes;
    private final boolean ownerDefault;

    Powers(String label, String description, List<String> nodes, boolean ownerDefault) {
        this.label = label;
        this.description = description;
        this.nodes = nodes;
        this.ownerDefault = ownerDefault;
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

    /** Whether the owner rank has this power. False for restrictions and automatic items. */
    public boolean ownerDefault() {
        return ownerDefault;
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
