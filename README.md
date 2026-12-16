# 2B Companion

Companheira de IA do [0FF-GR1D](https://alexandre-augusto-art.github.io/0FF-GR1D_WEB/). Conversa, checa links e boatos,
orienta sobre segurança digital e manifestações. A IA roda no aparelho.

**Estado: 0.4, em desenvolvimento.** O Android compila, mas ainda não foi testado em celular. No Windows, a versão de teste abre e conversa. A IA foi testada no Windows com
Qwen3 0.6B e Gemma 4 E2B (texto e imagem).

## O que faz

- Tem rosto e história: pisca, mexe a boca ao responder e fica vermelha em alerta. Veja [a personagem](docs/PERSONAGEM.md).
- Conversa no dia a dia, com personalidade de ativista hacker, por cima de outros apps (bolha) ou como assistente do Android.
- Traz a notícia do W4K3 PR0T0C0L com o vídeo do dia, a mensagem do dia, os próximos atos por estado, o que levar a um protesto e as ferramentas do site.
- Avisa quando sai novidade, com notificação comum do Android e mensagem na conversa. Sem servidor: o app consulta o site.
  O aviso do W4K3 traz a capa e o vídeo. O de atos traz só convocações com data, no seu estado, que dá para ir pessoalmente.
- Recebe fotos e vídeos: a 2B vê a foto, ou 4 quadros do vídeo, sem som. No Windows, só fotos por enquanto.
- Três abas: CHAT, TOOLS (todas as ferramentas do site do 0FF-GR1D numa grade de blocos com arte pontilhada) e OTHERS (modelos, memória, inspetor e ajustes).
- A lista de TOOLS vem de `data/tools.json` no site: ferramenta nova aparece sem atualizar o app e pode virar aviso. Cada item também ensina a 2B: `skill` diz o que ela faz e quando sugerir, `keywords` faz a 2B lembrar dela, e `list` aponta um arquivo `data/*.json` do próprio site que ela lê e mostra na conversa (como a agenda de Eventos). O site só pode pedir para ler e mostrar, nunca outra ação. Uma ferramenta também pode oferecer uma função em `run` (por exemplo, o Fact Check de link): no Android, a 2B abre a página escondida, chama `window.OFFGRID_2B[fn]` com o link que você mandou e mostra o resultado. O código roda dentro da página, sem acesso ao app. No Android, as páginas abrem dentro do app, com câmera para o F4C3 SC4N.
- O vídeo do W4K3 toca na conversa com voltar e adiantar 10 s, pausar, barra de tempo e som, e tem SALVAR e COMPARTILHAR. No Windows, abre no player do sistema e tem só SALVAR.
- Lê a tela quando você pede ou, se você ligar, sempre que tocar na bolha. A leitura só é usada se você enviar.
- Analisa links sem abri-los, com as mesmas regras do Fact Check do site.
- No Windows, pode fazer tarefas no PC com o [Hermes Agent](docs/HERMES.md): você pede na conversa, ele age, e ações de risco esperam o seu APROVAR. Desligado por padrão. O Hermes também ganha as ferramentas do site por MCP.
- Responde com o conteúdo do 0FF-GR1D e guias embutidos, mostrando as fontes.
- Busca na web só se você ligar. Fica ligada até você desligar e aparece no topo da conversa.
- Pesquisa crítica, se você deixar: perguntou sobre empresa, governo, gente pública ou notícia, a 2B pesquisa na hora na Wikipédia (em português e inglês, com as partes de críticas, processos e controvérsias) e no seu SearXNG, analisa quem lucra, quem paga o preço, quem fiscaliza e o efeito em direitos, e responde com fontes. O método está no app; o conteúdo vem da pesquisa, sem lista mantida à mão.
- Em urgências (golpe, conta invadida, prisão, gás) e direitos, mostra o guia conferido em vez da IA.
- Funciona sem modelo (guias e links) e offline depois de baixar um.
- Memória que você controla, inspetor do que a IA viu e do que saiu do aparelho, e botão de pânico.

## O que não faz

Não clica nem digita por você, não grava a tela, não ouve o microfone, não abre links recebidos e não tem telemetria própria.

## Compilar

Precisa de JDK 21 e Android SDK (plataforma 37.0). Defina `ANDROID_HOME`. Android 10 ou mais novo.

```
./gradlew :core:test                  # testes do núcleo
./gradlew :androidApp:assembleDebug   # APK em androidApp/build/outputs/apk/debug
./gradlew :desktopApp:run             # Windows
```

Se o Gradle falhar com `Unable to establish loopback connection` no Windows, defina
`JAVA_TOOL_OPTIONS=-Djdk.net.unixdomain.tmpdir=C:/pasta-que-nao-existe` e tente de novo: isso faz o Java usar TCP.

## Organização

| Pasta | O que tem |
|---|---|
| `core` | cérebro: busca local, links, prompt, modelos, rede, dados cifrados. Sem Android nem Windows |
| `ui` | telas em Compose, iguais nos dois sistemas |
| `androidApp` | bolha, captura, assistente, Keystore |
| `desktopApp` | janela flutuante, captura, DPAPI |

Voz e regras da 2B: `core/.../chat/Persona.kt`. Guias: `core/src/main/resources/seed/guides.json`.

Windows sem instalar: `./gradlew :desktopApp:createDistributable` gera `desktopApp/build/compose/binaries/main/app/2B Companion/`.

Mais: [privacidade](docs/PRIVACIDADE.md) · [arte da personagem](docs/AVATAR.md) · [próximos passos](docs/ROADMAP.md)

## Licença

Código sob [MIT](LICENSE). A imagem da personagem e o nome não fazem parte dessa licença. O conteúdo baixado do site e
das agências pertence aos seus autores. Motor: [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) (Apache-2.0).
Modelos Gemma 4 E2B e Qwen3 0.6B (Apache-2.0) são baixados à parte.
