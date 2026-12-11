# Asthen Essentials

Plugin **Paper 26.3** (Java 25): menu, homes, TPA, painel de administração e moderação. Independente do DiscordKitBridge e compatível com o LobbyGuard.

## Menu — `/menu` ou `!menu`
- **Java:** abre um menu de baú (os itens são botões; nada pode ser pego).
- **Bedrock:** abre um formulário nativo (precisa do **Floodgate**; sem ele, o baú aparece também no Bedrock via Geyser).
  O título fica em negrito dourado e cada botão tem cor em negrito e um ícone do próprio Minecraft (cama, pérola do Ender,
  jogadores, "+", lixeira, seta). Os ícones usam texturas do jogo; se algum não existir na versão do cliente, o botão aparece
  só com o texto colorido. O estilo fica em `BedrockMenu.java`.
- Opções: Minhas homes (ir, criar, apagar), Voltar ao lobby (se houver LobbyGuard), Pedir teleporte (lista de jogadores online) e Configurações.
- **Criar home:** antes de criar, o menu pergunta o **nome** da home. No Bedrock aparece um formulário com campo de texto; no Java
  você digita o nome no chat (a mensagem não aparece para os outros). `pular` ou em branco usa um nome automático (`home`, `home2`...),
  `cancelar` volta. Espaços viram `_` ("Minha casa" vira `Minha_casa`); aceita letras com acento, números, `_` e `-`, até 24 caracteres.
  Nome repetido é recusado (não sobrescreve a home existente).

## Pedidos de teleporte (`/tpa`)
- Quando alguém pede para ir até você, abre na hora um menu com **ACEITAR** e **NEGAR** (formulário no Bedrock, baú no Java).
  A mensagem com `/tpaccept` e `/tpdeny` continua aparecendo no chat também.
- **Menu > Configurações > Janela de pedidos de TP** liga e desliga esse menu **para cada jogador** (padrão: ligada). Desligada,
  o jogador recebe só a mensagem no chat e usa `/tpaccept` ou `/tpdeny`. A escolha fica salva em `settings.json`.
- **Espera entre pedidos:** cada jogador só pode mandar um `/tpa` a cada **10 segundos** (`teleport.tpa-request-cooldown-seconds`),
  vale para todos, inclusive operadores. Isso é separado do intervalo de 10s entre teleportes (`teleport.cooldown-seconds`).

## Proteção dos itens especiais
O Menu Asthen (Estrela do Nether) e o Painel Admin (Vara de Blaze) não viram outra coisa: não entram em **receitas**
(a estrela não vira sinalizador, a vara não vira pó de blaze), nem no **Crafter**, não servem de **combustível** de fornalha
e não passam pela **bigorna**. Continuam podendo ser largados, guardados e carregados. Uma Estrela do Nether ou Vara de Blaze
comum (sem a etiqueta do plugin) segue funcionando normalmente.

## Painel Admin
Item exclusivo de administradores (permissão `asthenessentials.admin`, padrão: op), separado do Menu Asthen.
- `/adminitem` (alias `/itemadmin`) entrega o item **Painel Admin** (Vara de Blaze; material em `admin-item.material`). Funciona em **qualquer mundo**.
  `/painel` abre o painel direto, sem o item. Quem não é admin não consegue usar o item, e ele é removido do inventário quando
  o jogador entra no servidor sem a permissão (por exemplo, um ex-admin).
- **Jogadores online** > escolher o jogador:
  - **Ver inventário** e **Ver baú do ender**: mostra tudo (inventário, hotbar, armadura, mão secundária e o baú do ender).
    **Clicar em um item pega a pilha inteira** e leva para o seu inventário (armadura e espada também). Se o seu inventário
    estiver cheio, o que não couber volta para o jogador. Não dá para colocar nem trocar itens de lugar. Cada clique é conferido
    com o que o jogador tem **naquele momento**: se ele mexeu no inventário enquanto você olhava, a tela é atualizada e nada é
    duplicado. Só funciona com o jogador online. Cada item pego fica registrado no console (quem pegou, o quê e de quem).
  - **Expulsar** (pede o motivo), **Silenciar** e **Banir**: escolhe o **tempo** (30 minutos, 2 horas, 1 dia, 7 dias, 30 dias ou
    permanente) e depois o **motivo** (opcional). Usam os mesmos comandos `/kick`, `/tempban`, `/ban` e `/mute`.
  - Não dá para se punir pelo painel.
- **Banidos** e **Silenciados**: lista com motivo, quem aplicou e o tempo restante; clicar em um nome remove a punição.

## Item do menu
O item **Menu Asthen** (Estrela do Nether) é um item comum: o jogador pode largar, guardar e perder à vontade.
Não há entrega automática. Ele é pego de duas formas:
- `/bussola` (alias `/menuitem`), em qualquer mundo;
- clicando com o botão direito em um **bloco de retirada** (por exemplo, um baú no lobby). O admin olha para o bloco e usa
  `/aessentials setpickup` (e `/aessentials removepickup` para desfazer). O baú não abre, só entrega o item. Quebrar o bloco o desregistra.

Botão direito com o item abre o `/menu` (baú no Java, formulário no Bedrock), **só na sobrevivência**.
O material fica em `menu-item.material`. **Não use `COMPASS`**: o WorldEdit usa a bússola como varinha de navegação e teleporta
o jogador para o bloco que ele olha. Bússolas do Menu Asthen da versão 0.3.0 são removidas do inventário quando o jogador entra.

## Clãs — `/clan`
Sem argumentos abre o menu (também em **Menu > Clã**, baú no Java e formulário no Bedrock). Sem custo.
- **Um clã por jogador:** quem já está em um clã não cria nem entra em outro. O líder não pode sair (use `/clan deletar`).
- **Um clã novo por semana:** cada jogador só abre 1 clã a cada `clan.create-cooldown-days` (7). Deletar o clã **não** zera a espera.
- Máximo de membros em `clan.max-members` (10) e de warps em `clan.max-warps` (5). Dados em `clans.json`.
- Comandos: `criar <nome> [tag]`, `convidar <jogador>`, `aceitar|recusar <clã>`, `pedir <clã>` (pedido de entrada), `pedidos`,
  `aceitarpedido|recusarpedido|expulsar <jogador>`, `sair`, `deletar`, `tag <tag>`, `bio <texto>`, `setwarp|delwarp|warp <nome>`, `lista`, `info [clã]`.
- Nome: letras, números, `_` e `-` (até 25, sem espaços). Tag: letras e números (até 6). Só o líder convida, expulsa, deleta e cuida das warps.
- Warps do clã usam a mesma espera de teleporte (5s, cancela se andar) e só valem nos mundos de `worlds.allowed`.

### Tag do clã no nome
A tag aparece **fora dos `< >` do chat**, antes do nome: `[OTG]<+ElbsxS1> oi`, e na lista de jogadores como `[OTG] ElbsxS1`. É só visual.
A cor vem dos códigos do Minecraft digitados na própria tag (`§` ou `&` + número/letra): `§6OTG` fica dourada, `§6§lOTG` dourada em **negrito**.
Java e Bedrock veem as cores. Os códigos de formato (`§l` negrito, `§o` itálico, `§n` sublinhado, `§m` riscado) duram até um `§r`, mesmo se vier uma cor depois.
Os colchetes `[ ]` seguem o estilo do começo da tag. Liga/desliga em `tags.enabled`.

### Cargos, renomear e limites do clã
- **Vice-líder:** o líder promove membros (Menu > Clã > Membros, ou `/clan vice|desvice <jogador>`). Quantidade em `clan.max-vice-leaders` (2; `0` desliga o cargo).
  O vice convida, aceita/recusa pedidos e expulsa membros comuns. Só o líder deleta, renomeia, mexe em tag, bio e warps, e promove ou tira vices.
- **Renomear:** `/clan renomear <novo nome>` ou Menu > Clã > Renomear clã, 1 vez a cada `clan.rename-cooldown-days` (7).
- **Limite de criação:** `clan.create-limit: global` = só 1 clã novo a cada `clan.create-cooldown-days` (7) **para o servidor inteiro**; `player` = 1 por jogador.
  Deletar o clã não zera a espera. **Admins** (`asthenessentials.admin`) criam, renomeiam e deletam quando quiserem, e os clãs deles não iniciam a espera dos outros.

### Controle de clãs e homes pelo Painel Admin
- **Painel > Clãs:** lista todos os clãs. Em cada um: ver membros e cargos, **tornar líder** (ou tirar a liderança escolhendo o sucessor), dar/tirar vice, expulsar,
  **banir dos clãs** (sai do clã e não entra nem cria clãs até desbanir, em *Banidos dos clãs*), ver as **warps** (ir até elas ou apagar), renomear e deletar.
- **Painel > Homes dos jogadores** (e **Homes** na tela de cada jogador): vê as homes de qualquer jogador, mesmo offline, **vai até elas** ou **apaga**.
- Toda ação de admin em clãs e homes fica registrada no console.

## Denúncias — `/denunciar <jogador> <motivo>`
Também em **Menu > Denunciar jogador**. Cada denúncia vira uma linha em `plugins/AsthenEssentials/reports.log` com data, **suspeito**,
denunciante e motivo (o arquivo só recebe linhas novas). Admins online (`asthenessentials.admin`) recebem um aviso. Permissão `asthenessentials.report`.

## Compatibilidade com o LobbyGuard
- Menu, `/home`, `/sethome`, `/delhome`, `/homes` e `/tpa` só funcionam nos mundos de `worlds.allowed` (padrão: `survival`),
  ou seja, nada disso vale no lobby. O Painel Admin funciona em qualquer mundo.
- O Asthen Essentials **não tem `/spawn`, `/setspawn` nem teleporte ao entrar**: o spawn e a entrada ficam com o LobbyGuard.
  Com o LobbyGuard instalado, o menu mostra "Voltar ao lobby" (roda o `/lob` dele, com a espera de 5s).
- Os teleportes do Asthen Essentials disparam o evento padrão de teleporte, então o LobbyGuard continua salvando o último
  local da sobrevivência normalmente.

## Comandos
| Quem | Comandos |
|---|---|
| Todos | `/menu`, `/bussola`, `/sethome [nome]`, `/home [nome]`, `/delhome <nome>`, `/homes`, `/tpa <jogador>`, `/tpaccept`, `/tpdeny` |
| Só operadores | `/adminitem`, `/painel`, `/kick`, `/ban`, `/tempban <jogador> <30m\|2h\|7d>`, `/unban`, `/mute [tempo]`, `/unmute`, `/aessentials reload\|setpickup\|removepickup` |

- Máximo de **5 homes** por jogador (`homes.max`).
- Teleportes têm **espera de 5s**, cancelada se o jogador se mexer (`teleport.warmup-seconds`), e intervalo de 10s entre um teleporte e outro.
- Não há economia, `/back` nem `/rtp`.
- Comandos de operador não aparecem para quem não pode usá-los.

## Instalação
1. Baixe o `.jar` em **Actions > Build > Artifacts** (o GitHub compila com JDK 25).
2. Coloque em `plugins/` (e o **Floodgate**, se houver jogadores Bedrock) e reinicie.
3. Dados em `plugins/AsthenEssentials/`: `places.json`, `punishments.json`, `settings.json`. Se vier da 0.4.0, os warps antigos em `places.json`
   são ignorados e somem na próxima gravação (as homes continuam).

## Testes
`./scripts/run-tests.sh` roda 43 testes (JDK puro) do núcleo. A camada do Paper/Floodgate foi só compilada contra stubs.

### Roteiro em jogo
- [ ] No lobby, `/aessentials setpickup` olhando para um baú; clicar nele entrega o Menu Asthen (não abre o baú); clicar de novo diz que já tem.
- [ ] Clicar com a Estrela do Nether **não teleporta** (WorldEdit); no lobby avisa que só funciona na sobrevivência.
- [ ] Na sobrevivência, botão direito abre o menu (Java: baú; Bedrock: formulário). O item pode ser largado e guardado em baú.
- [ ] `/home`, `/sethome`, `/tpa`, `/menu` no lobby: "só funciona na sobrevivência". `/spawn` não existe.
- [ ] Menu > Voltar ao lobby roda o `/lob` do LobbyGuard.
- [ ] Menu de jogador comum não tem Warps (removidos); `/warp` não existe mais.
- [ ] Menu > Minhas homes > Criar home aqui: Java pede o nome no chat (e a mensagem não aparece para os outros), Bedrock abre o formulário; nome repetido é recusado; `cancelar` volta.
- [ ] Menu Asthen na grade de craft com 9 estrelas/ouro etc. não oferece sinalizador; Painel Admin sozinho na grade não oferece pó de blaze (nem na grade 2x2, nem com shift-clique). Uma vara de blaze comum continua virando pó.
- [ ] Painel Admin como combustível de fornalha: não queima. Menu Asthen/Painel Admin na bigorna: sem resultado.
- [ ] `/adminitem` com op entrega o item; sem op dá "sem permissão". Botão direito abre o painel em qualquer mundo.
- [ ] Painel > jogador > Ver inventário: clicar em item, armadura, espada e item da mão secundária passa para o seu inventário e some do jogador (dentro do jogo dele). O mesmo no Ver baú do ender.
- [ ] Com o seu inventário cheio, o que não couber volta para o jogador; com o jogador mexendo no inventário, a tela atualiza e nada duplica.
- [ ] Não dá para colocar itens nem arrastar/mover na tela; Voltar funciona.
- [ ] Painel > Banir 30 minutos com motivo: o jogador é expulso, não consegue entrar e a mensagem mostra tempo e motivo; aparece em Banidos e clicar remove.
- [ ] Painel > Silenciar 30 minutos: o jogador não consegue falar; aparece em Silenciados; "Remover silêncio" libera. Expulsar com motivo funciona.
- [ ] 6ª home é recusada; teleporte espera 5s e cancela se andar; `/tpa` + `/tpaccept` entre dois jogadores na sobrevivência.
- [ ] `/tpa` para outro jogador: ele recebe o menu ACEITAR/NEGAR (Java: baú; Bedrock: formulário) e a mensagem no chat; ACEITAR e NEGAR funcionam.
- [ ] Menu > Configurações > desligar a janela: o próximo `/tpa` chega só no chat e `/tpaccept` funciona; religar volta a abrir o menu; a escolha sobrevive a reiniciar.
- [ ] Mandar dois `/tpa` seguidos (qualquer jogador, inclusive op): o segundo diz "Aguarde Ns" até passarem 10s.
- [ ] `/tempban Fulano 1m` e `/mute Fulano 1m`; reiniciar mantém homes, blocos de retirada, bans e mutes.

## Créditos
Inspirado em *Minecraft Essentials* de Paoeni (MIT). Nenhum código ou recurso do add-on foi copiado.


## 🔗 Ecossistema Asthen

Este projeto faz parte do ecossistema **Asthen**, um conjunto de plugins e ferramentas que trabalham juntos para integrar o servidor Minecraft, o gerenciamento de jogadores, o lobby, os comandos, os sistemas internos e o Discord.

**Projetos relacionados:**

- [AsthenEssencials](https://github.com/ElbsxS1/AsthenEssencials)
- [DiscordKitBridge](https://github.com/ElbsxS1/DiscordKitBridge)
- [Lobby-Guard](https://github.com/ElbsxS1/Lobby-Guard)
- [BOT-ASTHEN](https://github.com/contatorzlkz-prog/BOT-ASTHEN)

## Donos, cargos e poderes (`/dono`)

Só **donos** usam `/dono` (nem admin, nem op). O primeiro dono vem do `config.yml` (`owners: [SeuNick]`, vale quando você entra) ou do console (`dono add SeuNick`). Sem permissão para dar: o plugin concede sozinho aos donos.

- **Menu dos donos** (`/dono`, baú no Java e formulário no Bedrock): criar cargos, editar tag, dar/tirar cargo, gerenciar donos.
- **Tag do cargo** aparece antes do nome (chat, lista e em cima da cabeça do jogador), com cores/negrito (`&6&lADM`): `[ADM][OTG]<Nome> oi`. O cargo **DONO** (`&4&lDONO`) já existe, é só dos donos e não pode ser apagado.
- **Poder de cada cargo**: painel admin, teleporte (`/tp`), dar itens (`/give`), tempo e clima, voar, teleporte instantâneo (sem espera), menu em qualquer mundo, **homes extras**, **modos de jogo permitidos** (ex.: Staff só Sobrevivência e Espectador; troca pela vara, pelo painel ou `/modo`, sem `/gamemode`) e **permissões extras** (qualquer permissão do servidor, como `minecraft.command.kill`).
- **Prioridade**: o maior aparece primeiro na lista de cargos; cada jogador tem um cargo.
- Comandos: `/dono add|remover <jogador>`, `criar <cargo> <tag>`, `apagar`, `tag`, `dar <jogador> <cargo>`, `tirar`, `poder <cargo> <poder> on|off`, `modo <cargo> <modo> on|off`, `homes <cargo> <n>`, `permissao <cargo> add|remover <perm>`, `cargos`, `donos`.
- Dados em `ranks.json`. Não dê OP para quem tem cargo: OP ignora os limites dos cargos.

### Cargo ADM pronto (anti-corrupção)

O plugin cria sozinho, uma vez, o cargo **ADM** (`&c&lADM`). Os donos podem editar ou apagar depois.

- **Invulnerável**: não toma dano de nada, não morre (nem com `/kill`), não perde fome; no void volta ao spawn. Se morrer por algum plugin, não perde nem dropa nada.
- **Sem itens**: não dropa, não pega do chão, não abre baú, ender chest, mochila nem comércio e **não pega itens de jogadores** pelo painel (só olha). Sem `/give`.
- **Vara fixa**: o Painel Admin é entregue sozinho, fica sempre no inventário e não sai (nem drop, nem baú, nem moldura).
- **Sem kit**: o plugin não entrega nada além da vara. (Kits de outros plugins, como o DiscordKitBridge, precisam ser bloqueados lá.)
- **Teleporte imediato**: no painel, Jogadores online > jogador > **Teleportar até**; vai na hora, sem espera, em qualquer mundo.
- **Sobrevivência <-> Espectador sem comando**: agachado + botão direito com a vara, botão **Trocar modo de jogo** no painel, ou `/modo`. Ao sair do espectador dentro de uma parede, o plugin coloca o adm em cima do chão.
- Esses poderes (**Invulnerável**, **Sem itens**, **Vara fixa**) são opções de qualquer cargo no `/dono`. Os donos não recebem as três.
- O `/gamemode` do Minecraft também muda o modo dos outros jogadores, por isso só donos o recebem. Cargos usam `/modo`.
