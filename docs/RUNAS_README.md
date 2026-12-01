# As Sete Runas do Sol — relíquias para Curios (NeoForge 1.21.1)

Pacote `com.rptag.relic`. Já ligado em `Aura.init` e `AuraNetwork.register`.

## Dependência (Curios — o "baubles" do 1.21.1; Artifacts e Relics usam o mesmo)
build.gradle:
    compileOnly "top.theillusivec4.curios:curios-neoforge:9.5.1+1.21.1:api"
    runtimeOnly "top.theillusivec4.curios:curios-neoforge:9.5.1+1.21.1"
neoforge.mods.toml: dependência obrigatória de `curios`.
Só `RelicSlots.java` chama a API do Curios (1 linha: `isEquipped`). Se o nome mudar na sua versão, ajuste só ali.

## Importante sobre o mod Relics
Não consegui ler o código do Relics (a API dele é instável e o autor desaconselha addons), então as runas NÃO usam a API dele.
Elas funcionam do mesmo jeito (item de Curios, habilidades bloqueadas até pesquisar por constelação), mas com sistema próprio.
Convivem com Relics e Artifacts sem conflito. Se você me mandar o .jar/fonte do Relics, adapto para o sistema oficial dele.

## Slots
`data/curios/curios/slots/rune.json` cria um slot "Runa" (7 vagas) para o jogador. As runas também entram no slot `charm`
(tag `data/curios/tags/item/charm.json`). Se o ícone do slot aparecer quebrado, troque o "icon" no JSON.

## Como testar o desbloqueio
1. `/runa dar` (OP) entrega as 7 runas. Equipe no slot Runa (ou botão direito na runa).
2. Segure uma runa e aperte **N**: abre o céu de estrelas. O contorno da constelação aparece bem fraquinho; clique nas estrelas
   dela na ordem do contorno (as fechadas terminam voltando à primeira). Clique errado recomeça. Parado ~8 s, a próxima estrela pulsa.
   O servidor confere a sequência e então desbloqueia (som, efeito, mensagem).
3. **H** abre a roda (ou teclas 1–7). Cinza = não equipada, "✶ ?" = falta pesquisar.
Comandos de teste: `/runa pesquisar todas|1-7 [jogador]`, `/runa esquecer todas|1-7 [jogador]` (trava de novo), `/runa recarga [jogador]`.

Constelações: I sol (octógono), II gota, III coroa, IV olho, V raio (aberta), VI cruz, VII estrela {8/3}.

## Habilidades (números em `RuneLogic`, constantes no topo)
I Origem (90 s): cura 40% + Regeneração II 10 s.
II Sangue (passiva): 15% do dano causado vira vida, máx. 3 corações por golpe.
III Orgulho (60 s): Resistência II + sem repulsão por 12 s.
IV Memória (45 s): revela criaturas a 24 blocos (marcas visíveis através de paredes, só para você); hostis ficam vulneráveis, +25% de dano seu por 15 s.
V Conflito (30 s): explosão em 6 blocos, 10 de dano, fogo e repulsão (não afeta jogadores; `CONFLITO_PLAYERS`).
VI Sacrifício (75 s): escudo de 10 s, absorve 50% do dano até 40 pontos, para você e jogadores a 10 blocos.
VII Eternidade (180 s): arma por 30 s; no golpe fatal fica com 1 de vida, 3 s de invulnerabilidade, uma vez.
A pesquisa é por jogador (anexo salvo e mantido na morte). Todos os efeitos visuais são geometria, sem partículas.

## Para conferir ao compilar
1. `CuriosApi.getCuriosInventory(e).map(h -> h.isEquipped(Predicate))` (RelicSlots).
2. Eventos: `LivingIncomingDamageEvent`, `LivingDamageEvent.Pre/Post` (`getNewDamage/setNewDamage`), `LivingKnockBackEvent`.
3. `MobEffects.DAMAGE_RESISTANCE` (nome 1.21.1) e `RuneRenderTypes` (NO_DEPTH_TEST).
4. Formato dos JSONs de slot/entidade do Curios (`data/curios/curios/slots` e `.../entities`).
5. Não existe receita nem loot das runas: obtenha por `/runa dar` ou aba Ferramentas do criativo.

## v2 — modelos 3D e guia
- Cada runa agora é um modelo 3D de verdade (`models/item/rune_*.json`, 16 a 28 blocos por runa, frente e verso, `gui_light: front`):
  sol de ouro, cristal rubi, placa negra com ouro, cristal azul, rocha rachada com veios laranja, disco claro com aro dourado e sol de 16 raios.
  Todas usam uma única paleta (`textures/item/rune_palette.png`); os `rune_<nome>.png` antigos ficaram só como reserva.
  Gerador: se quiser mexer nos modelos, me peça que eu ajusto e regero.
- `GUIA_CONSTELACOES.png`: o desenho de cada constelação com as estrelas numeradas na ordem e setas.
- O contorno fantasma no jogo ficou mais visível (alpha 0,20 em vez de 0,13).

## v3 — novo 3D das runas (só o visual; a lógica não mudou)
- Cada runa é um modelo esculpido de 80 a 126 blocos com **textura pintada em alta resolução** (256x256, não mais paleta),
  frente e verso: Origem = selo-bússola de ouro com pedras e 8 espinhos; Sangue = cristal rubi facetado com sol de ouro;
  Orgulho = placa negra com anéis e chifres dourados; Memória = cristal azul com engastes de ouro; Conflito = rocha negra
  com veios de lava; Sacrifício = disco claro com aro dourado; Eternidade = sol de 16 raios com anel de fogo.
- **Efeitos:** `rune_<nome>_fx.png` é uma textura animada (8 quadros, interpolada): brilho que varre os cristais, lava pulsando,
  ondas de energia nos discos, estrela e orbe cintilando. As partes brilhantes usam `neoforge_data` (luz total, brilham no escuro).
- Runa solta no chão ganha aura em código (`RuneFxClient.groundAura`): sol girando, anéis e feixes de luz com a cor da runa.
- Removido o brilho de encantamento roxo (`isFoil`) para não sujar o dourado.
- `tools/relics_build.py` regenera tudo (`python3 tools/relics_build.py`), `tools/preview.py` gera a prévia.
- Para conferir: se algum disco mostrar frestas finas em forma de raios, é o encaixe das barras; me avise com print.
