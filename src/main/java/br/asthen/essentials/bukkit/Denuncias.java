package br.asthen.essentials.bukkit;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Player reports: written to reports.log and announced to the online admins. */
final class Denuncias {
    private Denuncias() {
    }

    static void enviar(AsthenEssentials plugin, Player denunciante, String nomeAlvo, String motivo) {
        String alvoNome = nomeAlvo == null ? "" : nomeAlvo.trim();
        String razao = motivo == null ? "" : motivo.trim();
        if (alvoNome.isEmpty()) {
            Msg.err(denunciante, "Informe o nome do jogador.");
            return;
        }
        if (razao.isEmpty()) {
            Msg.err(denunciante, "Descreva o motivo da denúncia.");
            return;
        }
        Player alvo = Bukkit.getPlayerExact(alvoNome);
        if (alvo == null) {
            Msg.err(denunciante, "Jogador " + alvoNome + " não está online.");
            return;
        }
        if (alvo.equals(denunciante)) {
            Msg.err(denunciante, "Você não pode denunciar a si mesmo.");
            return;
        }
        try {
            plugin.reports().add(denunciante.getName(), alvo.getName(), razao);
        } catch (IllegalStateException e) {
            Msg.err(denunciante, "Não consegui salvar a denúncia. Avise um admin.");
            plugin.getLogger().severe("Denúncia não gravada: " + e.getMessage());
            return;
        }
        Msg.ok(denunciante, "Denúncia contra " + alvo.getName() + " enviada.");
        for (Player admin : Bukkit.getOnlinePlayers()) {
            if (admin.hasPermission(AdminItem.PERMISSION)) {
                Msg.info(admin, "[Denúncia] " + denunciante.getName() + " denunciou " + alvo.getName()
                        + ". Motivo: " + razao);
            }
        }
    }
}
