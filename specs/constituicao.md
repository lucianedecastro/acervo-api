# Constituição do Acervo Carmen Brandão

A constituição reúne os princípios que valem para **toda** especificação, plano e tarefa do projeto. No Spec-Driven Development, ela é o primeiro documento que a agente lê antes de especificar qualquer coisa, e o último que ela confere antes de abrir um pull request. Quando uma spec entra em conflito com a constituição, a constituição vence, e a decisão volta para a responsável pelo produto.

## Artigo 1. Memória antes de mercado

O Acervo é, antes de tudo, um espaço de pesquisa e um memorial. O licenciamento de imagens é uma escolha de cada atleta, item por item.

- Nenhuma regra de licenciamento pode esconder do público um item de memória.
- Exigências de contrato e de autorização valem **só** para licenciar.
- Atletas históricas, cadastradas pela curadoria, ficam públicas sem conta e sem contrato.

## Artigo 2. Peso igual para todas as atletas

- Nada no texto, no layout ou nos dados sugere ranking, hierarquia ou número fixo de atletas.
- Listas seguem ordem alfabética ou cronológica. Cartões têm o mesmo tamanho.
- Os textos evitam "pioneira" e "pioneirismo": descrevem o feito específico, com fonte.
- A linguagem é neutra em relação ao esporte (nada de termos de uma modalidade usados como gerais).

## Artigo 3. A atleta é titular da própria memória

- A atleta decide se, como e em que condições os itens dela são usados.
- Só a curadoria publica. A atleta cadastra e envia; nada vai ao ar sem análise.
- O dinheiro de uma licença vai direto para a conta da atleta, na divisão combinada (padrão 85% atleta, 15% plataforma).

## Artigo 4. Quem aparece na imagem também decide

- Cada pessoa retratada autoriza até onde a imagem pode ser usada: pesquisa, editorial ou todos os usos.
- Uso comercial exige a autorização de **todas** as pessoas da imagem.
- Recusas são registradas e respeitadas. Nunca se pressiona ninguém.

## Artigo 5. Segurança e privacidade por padrão (LGPD)

- Dados pessoais nunca saem nas respostas públicas da API.
- Contratos e termos ficam em armazenamento privado, com links temporários.
- Toda rota nova declara quem pode acessá-la (público, `ATLETA`, `FOTOGRAFA`, `ADMIN`) e tem teste de segurança.
- Decisões da curadoria ficam no log de governança.
- Segredos só em variáveis de ambiente, nunca no código, nos PRs ou nos documentos.

## Artigo 6. Custo zero enquanto for MVP

- Só serviços com plano gratuito ou de teste (Render, Vercel, MongoDB Atlas, Cloudinary, Resend, Asaas sandbox, Polygon Amoy).
- Bibliotecas novas precisam ter licença livre e compatível (Apache 2.0, MIT, OFL).
- Sem uma variável opcional, a API sobe normalmente e só aquele recurso fica desligado.

## Artigo 7. Não quebrar o que já existe

- Links públicos não morrem: mudanças de endereço deixam redirecionamento (301 para robôs).
- Dados antigos continuam legíveis: status legados são convertidos, não descartados.
- Selos já gravados em blockchain continuam verificáveis (o prefixo do hash não muda).
- Rotas e campos antigos ficam por compatibilidade quando renomear custaria migração.

## Artigo 8. Qualidade verificável

- Toda mudança entra por pull request; a `main` é o que está em produção.
- `mvn verify` (API) e `tsc --noEmit` + `vite build` (site) passam antes do merge.
- Regra de negócio nova vem com teste automatizado.
- Telas novas são conferidas no navegador (desktop e celular), com API simulada quando preciso.
- A API é publicada **antes** do site sempre que o site depende de rota nova.

## Artigo 9. Acessibilidade

- Texto alternativo em toda imagem, navegação por teclado, foco visível, respeito a quem pede menos movimento.
- Toda informação visual (mapa, gráfico) tem equivalente em texto.
