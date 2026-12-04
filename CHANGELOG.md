# Changelog — DiscG

## 1.1.9
- cookies.txt: o DiscG usa só as linhas de cookies do YouTube/Google e ignora linhas quebradas.
  Antes, um arquivo exportado com cookies de todos os sites (ex.: mediafire) fazia o yt-dlp recusar
  o arquivo inteiro ("invalid Netscape format cookies file").
- Mensagem clara no chat quando o cookies.txt está inválido.
- Spotify: o nome do artista também é buscado no player embutido do Spotify (antes vinha "?" e a
  busca no YouTube ia só com o nome da música).
- Só o servidor precisa atualizar (protocolo 4, igual à 1.1.7/1.1.8).

## 1.1.8

### Spotify
- `/discg add` aceita link de música do Spotify (open.spotify.com/track/..., spotify.link/... ou spotify:track:...),
  e a tela do Custom Music Disc também.
- O áudio do Spotify tem DRM e não pode ser baixado: o DiscG lê o nome da música (oEmbed público do Spotify)
  e o artista (título da página), busca a mesma música no YouTube e baixa de lá.
  O disco mostra o nome do Spotify, não o do vídeo.
- Playlist, álbum e artista do Spotify são recusados com mensagem (só música).
- Como o download vem do YouTube, o cookies.txt também vale para links do Spotify.

### YouTube: "Sign in to confirm you're not a bot"
- O YouTube recusa downloads vindos de servidores de hospedagem. Agora o DiscG usa automaticamente
  um arquivo `<mundo>/discg/cookies.txt` (cookies do YouTube exportados do navegador), se ele existir.
  Cada download usa uma cópia, porque o yt-dlp regrava o arquivo.
- Mensagens de erro claras no chat: bloqueio "não sou um robô" (com ou sem cookies), vídeo privado,
  indisponível, com restrição de idade, link não suportado, HTTP 403.
- O yt-dlp se atualiza sozinho (no máximo a cada 2 dias), porque versões antigas quebram com o YouTube.
- /discg debug mostra se o cookies.txt foi encontrado.
- Protocolo continua 4: os clientes com 1.1.7 funcionam; só o servidor precisa da 1.1.8.

## 1.1.7 (NeoForge 21.1.x · Minecraft 1.21.1 · Java 21)

### Diagnóstico ("não funciona")
- O latest.log do servidor de 27/11 não tinha nenhum erro do DiscG, mas também nenhum pedido de música:
  a 1.1.6 não registrava sucesso, só falhas. Agora o log mostra cada passo com o prefixo "DiscG:":
  quem usou /discg add (e segurando o quê), instalação de yt-dlp/deno/ffmpeg, download pronto (tamanho e título),
  disco sem música na jukebox, jukebox esperando áudio, início da faixa (onde e para quantos jogadores) e parada (motivo).
- No cliente o latest.log mostra: recebendo, saída de áudio aberta (Hz/canais), tocando, parando.
- Novo /discg debug (OP): ferramentas instaladas, pasta de áudio, permissão para não-OP, integração com o
  Sophisticated, o que está tocando agora e o estado do disco na mão.

### Integração com Sophisticated Backpacks e Sophisticated Storage
- Os discos do DiscG tocam no upgrade de jukebox (API IDiscHandler do Sophisticated Core 1.4.2+):
  mochila nas costas (o som acompanha o jogador), mochila colocada no chão e baús/barris do Sophisticated Storage.
- Sem a integração, o upgrade tocaria a faixa silenciosa do disco.
- Parar no botão do upgrade, retirar o disco, tirar a mochila ou quebrar o bloco para a música para todo mundo.
- O DiscG lê a duração da faixa (OGG ou WAV), então "repetir" e "próxima" do upgrade funcionam na hora certa.
- Dependência opcional: sem o Sophisticated, nada muda.

### Receitas mais difíceis (com forma)
- Custom Disc: disco vanilla no meio, diamante nos 4 cantos, bloco de ouro em cima,
  fragmento de ametista nos lados e bloco musical embaixo.
- Custom Music Disc: disco vanilla no meio, esmeralda nos 4 cantos, bloco de ouro em cima,
  fragmento de eco nos lados e jukebox embaixo.

### Outros
- Protocolo de rede versão 4: servidor e clientes precisam da 1.1.7.

## 1.1.6 (NeoForge 21.1.172 · Minecraft 1.21.1 · Java 21)

### Correção urgente: música que não parava ao quebrar a jukebox
Causas encontradas na 1.1.5:
- A faixa era identificada pelo ID do **disco**, não pela jukebox. Com o mesmo disco (cópia) em duas jukeboxes,
  a segunda substituía a primeira no mapa e a primeira ficava "órfã", tocando até o fim sem poder ser parada.
- Corrida no cliente: a reprodução começava numa thread nova e só se registrava depois de abrir o áudio.
  Se o "parar" chegasse nesse intervalo, era ignorado e a música começava mesmo assim.
- Todos os pedaços de áudio (WAV de dezenas de MB) eram enviados de uma vez; o "parar" chegava atrasado atrás deles.
- Só parava quando um jogador quebrava a jukebox ou tirava o disco com a mão vazia. Explosão, /setblock,
  funil retirando o disco ou clicar com um item na mão (que ejeta o disco) não paravam nada, e o aviso de
  parada ia só para quem estava a até 64 blocos.

Correções:
- Cada reprodução tem um ID de sessão próprio; parar uma jukebox afeta só a faixa dela.
- O servidor confere **todo tick** se a jukebox ainda existe, ainda tem aquele disco e ainda está tocando.
  Se não, manda parar para **todos** os jogadores (quebra, explosão, /setblock, funil, troca de disco, retirada).
- O cliente também confere sozinho, todo tick, se a jukebox e o disco ainda existem na posição e na dimensão
  da faixa; se não, para na hora.
- Sessões paradas entram numa lista: pacotes atrasados (início ou pedaços) nunca reiniciam a faixa.
- O áudio é enviado aos poucos (2 pedaços de 256 KB por tick), então o "parar" nunca fica preso na fila.
- Para ao sair do mundo, ao desconectar, ao trocar de dimensão e ao fechar o servidor.
- Pausar o jogo (singleplayer) agora pausa e retoma a música, em vez de pará-la para sempre.

### Item Custom Disc
- O item `discg:custom_discg` (mesmo ID da 1.1.5, discos salvos continuam válidos) agora se chama **Custom Disc**
  e tem modelo próprio (antes aparecia com a textura roxa e preta de "modelo faltando").
- Receita sem forma: 1 disco de música vanilla (qualquer um) + 1 barra de ouro + 1 barra de ferro + 1 diamante.
  Usa a tag `discg:vanilla_music_discs` com os 19 discos vanilla da 1.21.1.
- `/discg add` só aceita o Custom Disc; discos vanilla são recusados com a receita na mensagem.

### Custom Music Disc (vindo do mod Custom Music Disc, Fabric 1.20.1)
- Novo item `discg:custom_music_disc`: clique com o botão direito para abrir a tela com título, artista e
  link direto do áudio (http/https). O servidor baixa e converte do mesmo jeito que o Custom Disc.
- Receita: 1 disco vanilla + 1 barra de ouro + 1 barra de ferro + 1 esmeralda.
- Os dois discos usam o mesmo sistema de áudio corrigido; só muda de onde vem a música.

### Comandos
- `/discg give [jogador] [custom|music]` (OP): sem jogador, entrega para quem executou.
- `/discg info`: mostra título, artista, URL e status (baixando / pronto / áudio não encontrado).
- `/discg clear`: apaga a música e mantém o item como Custom Disc (nome da bigorna preservado).
- `/discg remove`: desfaz o disco em disco vanilla (13, ou 11 para o Custom Music Disc), mantendo o nome da bigorna.
- `/discg admin music on|off|status`: agora funciona também pelo console; `off` bloqueia `/discg add`
  e a tela do Custom Music Disc para quem não é OP. Salvo em `<mundo>/discg/settings.properties`.
- Mantidos: `/discg add <URL do YouTube>`, `/discg stop`, `/discg help`.

### Título da faixa
- O título vem do yt-dlp (ou do que foi digitado na tela) e aparece no tooltip do disco, no `/discg info`
  e na mensagem "Tocando agora" quando a música começa.

### Outros
- Áudio agora em OGG Vorbis (cerca de 10x menor que o WAV); os WAV da 1.1.5 continuam tocando.
- Volume segue Geral × "Jukebox/Blocos musicais" e cai linearmente até 64 blocos (como a jukebox vanilla).
- Instalador do ffmpeg aponta para o repositório oficial (BtbN/FFmpeg-Builds).
- Protocolo de rede versão 3: cliente e servidor precisam estar na 1.1.6 (o NeoForge avisa se não estiverem).
