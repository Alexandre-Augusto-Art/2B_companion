# Privacidade e segurança

## O que sai do aparelho

| Quando | O quê | Para quem |
|---|---|---|
| Você toca em ATUALIZAR ou pede notícia, mensagem ou atos | pedido dos arquivos públicos do site | GitHub Pages |
| Avisos ligados, cerca de uma vez por hora | pedido dos mesmos arquivos; os estados que você escolheu não vão | GitHub Pages |
| Aviso do W4K3 chega, ou você toca em ASSISTIR | a capa e o vídeo do dia; o vídeo não baixa sozinho em dados móveis | GitHub Pages |
| Você baixa um modelo | pedido do arquivo | Hugging Face |
| WEB ligada, a cada pergunta (menos papo e atalhos do site) | só as palavras principais da pergunta | Wikipédia ou o seu SearXNG |
| Pesquisa crítica ligada (ou WEB ligada), quando você pergunta sobre empresa, governo, gente pública ou notícia | só o assunto ("palantir"), sem as palavras de conversa; 3 a 5 pedidos por pergunta | Wikipédia em português e inglês, e o seu SearXNG se houver |
| Você manda um link para checar (Android, com páginas dentro do app e sem Tor) | a página do Fact Check abre escondida e recebe só o link; a análise roda no aparelho e o site do link não é aberto | GitHub Pages (a página) |
| Mãos no PC ligadas (Windows), você pede uma tarefa | o pedido vai para o Hermes neste PC (`127.0.0.1`); a 2B recusa outro endereço. O que o Hermes manda para fora depende do modelo e das ferramentas configurados nele | o próprio PC (e quem o Hermes chamar) |
| Você toca numa fonte | o link abre no navegador | o site da fonte |
| Você abre uma ferramenta em TOOLS (Android) | a página do 0FF-GR1D abre dentro do app, sem Tor; o que a página carrega de fora (fontes, bibliotecas) também vai | GitHub Pages e quem a página chamar |

Tela, fotos, vídeos, memórias e histórico nunca entram na busca. O seletor do Android entrega só o arquivo escolhido, sem acesso à galeria. O que o app pediu à rede aparece no Inspetor. Sem Tor, esses serviços
veem seu IP. Os pedidos se identificam como `2B-companion` com o endereço do projeto no GitHub, como a Wikipédia pede: é igual
para todo mundo e não diz quem usa.

## O que fica guardado

Ajustes, memórias, cópia do conteúdo do site, os últimos 20 avisos e, se você ligar, conversas. Cifrados com AES-256-GCM: chave no Keystore
(Android) ou protegida pela conta do Windows. Capturas, fotos e vídeos que você manda ficam só na memória: a conversa guardada leva só o texto. Os últimos 5 vídeos do W4K3 ficam no cache do app e somem no pânico. Se você tocar em SALVAR, a cópia vai para a galeria (Filmes/0FF-GR1D) ou para a pasta escolhida no Windows, e o pânico não apaga essa cópia. COMPARTILHAR entrega o vídeo só ao app que você escolher. Backup do sistema desligado no Android.

## Limites, sem promessa

- Avisos: GitHub vê que o seu IP consulta o site de hora em hora. O texto aparece na tela bloqueada se o Android mostrar
  conteúdo de notificações; escondido, ele diz só que há um aviso novo.
- "Ler a tela sozinha": o Android mantém a autorização aberta e mostra o aviso dele. Entre uma leitura e outra, a 2B não
  recebe imagem. Pare pela notificação ou nos Ajustes.
- Quem pega o aparelho **desbloqueado** lê o que o app lê.
- O pânico apaga a chave e os arquivos. A memória do aparelho pode reter restos, mas cifrados. O modelo não é cifrado.
- O modelo erra. Por isso há fontes, avisos por regras e remoção de links que não vieram das fontes.
- Texto malicioso na tela ou na web pode tentar enganar a IA. Um filtro tira as ordens mais comuns de textos, não de
  imagens, e não pega tudo. Ela não tem poder de agir, só de responder.
- Como assistente padrão, o Android entrega a tela a cada chamada. Desligue nos ajustes do sistema se não quiser.
- O suporte a Tor ainda não foi verificado num celular com captura de rede. Não dependa dele em situação de risco.

## Páginas do site dentro do app (Android)

Só páginas de alexandre-augusto-art.github.io abrem dentro do app; link para outro site vai ao navegador. A câmera só é liberada para o site do projeto, quando a página pede (F4C3 SC4N) e você deixa no aviso do Android. Fotos e vídeos que a página pede vêm do seletor do Android, só o que você escolher. Essas páginas não passam pelo Tor, mesmo com ele ligado: o app avisa no topo. Cookies, dados guardados pelas páginas e o cache somem no pânico. O navegador do app se identifica como 2B (`0FFGR1D-2B/1` no user agent) para a página mostrar só o conteúdo; o GitHub Pages vê essa marca, como já vê que é um Android. Em Ajustes dá para desligar e voltar a abrir no navegador.
