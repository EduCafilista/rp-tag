# Wizarding Wands — Progressão Mágica (addon)

Addon para o **Wizarding Wands 1.0.1** (NeoForge 1.21.1) que implementa a seção 9 do documento: ninguém usa feitiço só por ter varinha. É preciso aprender (com professor, aula, livro, pergaminho, manuscrito, biblioteca ou tutor) e depois dominar (Aprendido → Praticante → Proficiente → Mestre).

É um mod **separado** do Wizarding Wands: o jar original continua intacto, e os dois vão juntos na pasta `mods` do **servidor e dos clientes**.

---

## Como compilar

Precisa do JDK 21.

```
./gradlew build
```

O jar sai em `build/libs/wwprogressao-1.0.0.jar`. O jar do Wizarding Wands está em `libs/`, mas só é usado para compilar: ele **não vai embutido** no addon.

O projeto também tem `.github/workflows/build.yml`. Se você subir a pasta para um repositório no GitHub, o Actions gera o jar sozinho, do mesmo jeito que acontece no rp-tag.

Para testar:
- `./gradlew runClient` abre o cliente já com o Wizarding Wands.
- `./gradlew runServer` abre um servidor de teste na pasta `run-server/`.

---

## Como funciona por dentro (segurança)

O Wizarding Wands guarda o que o jogador sabe em um número com 1 bit por feitiço. O addon substitui essa resposta, **sempre no servidor**, em quatro pontos:

| Onde | O que o addon faz |
|---|---|
| `SpellProgress.learned / canCast` | responde com o registro do addon |
| `WandItem.canCast` | a varinha pergunta ao addon antes de conjurar |
| `SpellCasting.cast / startChannel / tickChannel` | barreira final: qualquer caminho que chegue à execução do feitiço (clique, tecla, roda de feitiços, pacote forjado, outro mod) é bloqueado aqui |
| `SpellProgress.learn` | a compra por XP no Livro de Feitiços (tecla K) só funciona se o feitiço tiver o método `xp` |

O cliente recebe o resultado pelo próprio pacote de sincronização do Wizarding Wands. Por isso a roda de feitiços, o livro e o toast de "Feitiço aprendido!" mostram exatamente o que o servidor libera. Se alguém mexer no próprio cliente, só muda o que aparece na tela dele: o servidor continua barrando.

Outros detalhes:
- O "Lumos de graça" do mod original deixa de existir. O jogador começa sabendo apenas os feitiços marcados com `"inicial": true`.
- Jogadores falsos (Deployer do Create e outros) não conjuram, a menos que `jogadores_falsos_podem_conjurar` seja `true`. Assim não dá para contornar a progressão com automação.
- O modo criativo ignora as restrições (`criativo_ignora_restricoes`).
- Os comandos `/wand` do mod original continuam funcionando e passam a gravar no registro do addon.

### Onde ficam os dados

- **Progresso:** `world/data/wwprogressao.dat` (SavedData do mundo). Isso inclui jogadores, professores, turmas e zonas. Fica tudo no servidor, sobrevive a reinícios e permite ensinar ou consultar jogadores **offline**.
- **Regras:** `config/wwprogressao/progressao.json`. O arquivo é criado na primeira vez que o servidor abre. Depois de editar, use `/magia recarregar`.

Para cada feitiço, o registro de cada jogador guarda:
- o estado (aprendido ou em aprendizado);
- o nível de domínio e os pontos;
- a data e a hora em que aprendeu;
- quem ensinou e por qual método;
- o progresso de estudo em andamento (manuscrito, biblioteca ou aula).

---

## Comandos

`/magia` (atalho: `/magic`). Sem argumentos, mostra uma ajuda de acordo com o seu cargo.

### Todos os jogadores
| Comando | O que faz |
|---|---|
| `/magia meus` | sua ficha: feitiços, domínio, datas, professores e o que está aprendendo |
| `/magia info <feitiço>` | categorias, etapa, métodos e requisitos, com ✔/✘ para você |
| `/magia feiticos [categoria]` | lista de feitiços por categoria |
| `/magia pesquisar [feitiço]` | pesquisa dentro de uma zona de biblioteca |
| `/magia aula entrar <professor>` · `aula sair` · `aula status` | participar de aulas |
| `/magia tutor ensinar <aluno> <feitiço>` | só para quem foi autorizado como tutor |

### Professores (e admins)
| Comando | O que faz |
|---|---|
| `/magia ensinar <jogadores> <feitiço>` | ensino direto; checa os requisitos e mostra o que falta |
| `/magia esquecer <jogadores> <feitiço>` | remove o conhecimento |
| `/magia dominio <jogadores> <feitiço> <nível>` | avaliação: define o domínio (`aprendido`, `praticante`, `proficiente`, `mestre` ou um número) |
| `/magia avaliar <jogador> <feitiço>` | mostra o progresso, com botões para cada nível |
| `/magia painel <jogador>` | ficha com botões [Ensinar] [+] [-] [x] |
| `/magia lista <jogadores>` · `/magia quem <feitiço>` | consultas (incluem jogadores offline) |
| `/magia aprovar` / `desaprovar <jogadores> <feitiço>` | requisito "aprovação de professor" |
| `/magia ano <jogadores> <n>` | ano escolar (se `professores_definem_ano`) |
| `/magia evento adicionar\|remover <jogadores> <evento>` | marca a participação em eventos |
| `/magia item <livro\|pergaminho\|manuscrito> <feitiço> [jogadores]` · `/magia item grimorio [jogadores]` | entrega itens de estudo |
| `/magia tutor autorizar\|desautorizar <jogadores>` | libera alunos para ensinar outros |

O professor só ensina, avalia e aprova os feitiços que o admin permitiu para ele.

**Interface rápida:** agache e clique com a varinha em um aluno. A ficha dele abre no chat com botões. Enquanto você está agachado com a varinha, clicar em outro jogador não conjura nada.

### Turmas
`/magia turma criar <nome> [ano]` · `adicionar <nome> <jogador>` (um por vez, ou um seletor como `@a[distance=..10]`) · `remover` · `listar [nome]` · `ensinar <nome> <feitiço>` · `ano <nome> <n>` · `apagar`

### Aulas (o professor conduz, o sistema só registra)
1. `/magia aula iniciar <feitiço> [turma <nome>]`. Quem estiver por perto recebe o botão **[Participar]**. Os alunos da turma entram automaticamente.
2. O professor explica e demonstra no RP. Os alunos fazem os exercícios.
3. Use `/magia aula alunos` para ver cada aluno com o botão **[Aprovar]** ou o que falta para ele.
4. Use `/magia aula aprovar <alunos>` ou `/magia aula aprovar todos`. Só aprende quem o professor aprovar.
5. Use `/magia aula encerrar`. A presença de todos fica registrada, o que vale para o requisito `aula_obrigatoria`, e a aula também conta no histórico escolar do Wizarding Wands.

Nada acontece automaticamente: o feitiço só é concedido quando o professor aprova.

### Admins
| Comando | O que faz |
|---|---|
| `/magia professor adicionar\|remover <jogador>` | cadastra ou remove professores |
| `/magia professor permitir\|proibir <jogador> todos` | libera ou bloqueia todos os feitiços para o professor |
| `/magia professor permitir\|proibir <jogador> feitico <id>` | libera ou bloqueia um feitiço específico |
| `/magia professor permitir\|proibir <jogador> categoria <id>` | libera ou bloqueia uma categoria |
| `/magia professor lista` | mostra os professores e o que cada um pode ensinar |
| `/magia autorizar` / `revogar <jogadores> <feitiço>` | requisito "autorização administrativa" |
| `/magia categoria <jogadores> <categoria>` | concede todos os feitiços da categoria |
| `/magia ensinar <jogadores> <feitiço> forcar` | ignora os requisitos |
| `/magia resetar <jogadores>` | zera a progressão |
| `/magia zona criar <nome> <treino\|biblioteca> <raio>` · `zona remover` · `zona lista` | zonas no lugar onde você está |
| `/magia etapa definir <feitiço> <ano>` · `etapa listar` | edita o ano mínimo e salva na config |
| `/magia recarregar` | recarrega o JSON |

---

## Estudo independente

| Forma | Como funciona |
|---|---|
| **Livro** | Clique direito para aprender, se cumprir os requisitos. Por padrão não é consumido, então pode ficar na biblioteca da escola. |
| **Pergaminho** | Igual ao livro, mas se desfaz depois de lido. |
| **Manuscrito** | Precisa ser decifrado em várias sessões (`estudos_manuscrito_padrao`, padrão 3), com um intervalo entre elas (`minutos_entre_estudos_manuscrito`). |
| **Grimório** | Clique direito para abrir a sua ficha de conhecimentos. |
| **Biblioteca** | `/magia pesquisar` dentro de uma zona de biblioteca. Cada pesquisa avança um feitiço que você tem condições de aprender, até completar o número de pesquisas necessário. |
| **Zona de treino** | Usar feitiços dentro dela rende mais pontos de domínio (`multiplicador_zona_treino`). |
| **Tutor** | Um aluno autorizado, com domínio mínimo no feitiço (padrão: Proficiente), ensina outro aluno que esteja perto. |
| **Exploração** | Pergaminhos e manuscritos aparecem nos baús das estruturas. As tabelas, chances e feitiços ficam na lista `loot` da config, sem precisar de datapack. |

Todas as formas respeitam os requisitos e os métodos permitidos para cada feitiço.

Os itens são itens vanilla (livro, papel, livro encantado) com dados próprios, nome e brilho. Se quiser trocar o visual depois, mude `estudo.item_*` para outro item ou use CEM/resource pack.

---

## Domínio

- O nível sobe usando o feitiço, mas com freios: `pontos_por_uso`, `limite_pontos_por_dia` por feitiço e `intervalo_minimo_segundos` entre usos que contam.
- Com os padrões (máximo de 20 pontos por dia), um aluno vira **Praticante** em cerca de 2 dias e **Proficiente** em cerca de 8 dias usando o feitiço. Não é preciso spammar centenas de vezes.
- Acima de `nivel_maximo_por_uso` (padrão: Proficiente), o nível só sobe com a avaliação de um professor.
- Para desligar a evolução por uso, coloque `"evolucao_por_uso": false`. Aí o domínio sobe só pelos professores.
- Os níveis **não alteram o dano nem os efeitos** dos feitiços, como pedido. Eles ficam guardados de forma independente e servem como pré-requisito ("Protego exige Expelliarmus Proficiente"). Bônus por nível podem ser ligados depois, sem mudar os dados salvos.

---

## Configuração (`config/wwprogressao/progressao.json`)

Exemplo de um feitiço:

```json
{
  "id": "expecto_patronum",
  "nome": "Expecto Patronum",
  "categorias": ["especial", "avancado", "defensivo"],
  "ano_minimo": 6,
  "anos_exclusivos": [],
  "metodos": ["professor", "aula"],
  "requisitos": {
    "feiticos": [{ "id": "protego", "dominio": "praticante" }],
    "aprovacao_professor": true,
    "autorizacao_admin": false,
    "aula_obrigatoria": true,
    "eventos": []
  },
  "inicial": false,
  "desativado": false,
  "custo_xp": 12,
  "estudos_manuscrito": 0,
  "pesquisas_biblioteca": 0,
  "dominio_minimo_tutor": ""
}
```

O que cada campo controla:

- **`metodos`**: por quais caminhos o feitiço pode ser aprendido. As opções são `professor`, `aula`, `livro`, `pergaminho`, `manuscrito`, `biblioteca`, `tutor` e `xp`. Admins sempre podem ensinar.
- **`requisitos`**: o que o jogador precisa ter antes de aprender.
  - Um professor ensinando (ou uma aula) já conta como "aprovação de professor".
  - Um admin ensinando conta como "autorização administrativa".
- **Requisitos de categoria**: as categorias também têm um bloco `requisitos`, que vale para todos os feitiços delas. Por exemplo, `proibido` já vem com `autorizacao_admin: true`.
- **`anos_exclusivos`**: deixa o feitiço restrito a certas etapas. Exemplo: `[3]` significa que só alunos do 3º ano podem aprender.
- **`desativado`**: suspende o uso para todo mundo, inclusive para quem já aprendeu. Útil em eventos.
- **Feitiços novos**: se o Wizarding Wands ganhar feitiços numa atualização, eles entram na config sozinhos, na categoria `especial`, com os métodos professor e aula.

Regras gerais que também ficam na config: níveis de domínio (nomes, pontos, cores), limites de uso, itens de estudo, intervalos, raios de aula e de tutor, permissão de admin, fuso horário e mensagens.

### Progressão padrão (dá para mudar tudo)

| Ano | Feitiços |
|---|---|
| 1º | Lumos (inicial), Wingardium Leviosa, Alohomora, Expelliarmus (com aula obrigatória) |
| 2º | Episkey, Accio, Aguamenti, Incendio |
| 3º | Depulso, Glacius, Stupefy |
| 4º | Confringo, Petrificus Totalus, Protego |
| 5º | Bombarda (com aprovação de professor) |
| 6º | Expecto Patronum (com aula obrigatória e aprovação); Sectumsempra (proibido) |
| 7º | Crucio, Avada Kedavra (proibidos: exigem autorização de admin) |

A compra por XP no Livro de Feitiços vem **desligada** em todos os feitiços. Para liberar um feitiço, acrescente `"xp"` nos `metodos` dele.

### Jogadores que já tinham feitiços

Por padrão, todo mundo começa do zero com o addon. Para aproveitar o que cada jogador já tinha comprado no livro original, coloque `"importar_progresso_antigo": true` **antes** de os jogadores entrarem pela primeira vez com o addon.

---

## Primeiros passos no servidor

```
/magia professor adicionar Fulano
/magia professor permitir Fulano categoria basico
/magia turma criar Primeiro_Ano 1
/magia turma adicionar Primeiro_Ano Aluno1
/magia turma adicionar Primeiro_Ano Aluno2
/magia zona criar Biblioteca_Central biblioteca 20
/magia zona criar Sala_de_Duelos treino 15
```
