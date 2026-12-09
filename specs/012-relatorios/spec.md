# 012 — Relatórios do Admin em PDF e Excel: especificação

- **Status:** entregue em 06/12/2026
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

Para apresentar o Acervo a apoiadores, editais e à banca, a responsável precisava de números e da linha do tempo em documentos prontos, com a identidade visual do site, sem montar nada à mão.

## Histórias de usuária

- Como **curadora**, quero baixar um panorama do acervo em PDF e em Excel.
- Como **curadora**, quero baixar a linha do tempo dos marcos em PDF e em Excel, inclusive uma versão de trabalho com rascunhos.

## Requisitos funcionais

- **RF-01.** Panorama: números principais, atletas por região, categoria, estado, modalidade e cidade natal, itens públicos por tipo e estados ainda sem atletas.
- **RF-02.** O Excel do panorama tem uma aba por tabela e a aba Atletas com a lista completa e filtros.
- **RF-03.** Linha do tempo: capa e marcos por década, com ano, atleta, modalidade, foto, descrição e fonte com link.
- **RF-04.** Opção de incluir marcos em rascunho, marcada na capa e em cada marco como versão de trabalho.
- **RF-05.** Os arquivos seguem a identidade visual do site (cores e fontes).

## Regras de negócio

- **RN-01.** Só contam atletas com perfil público e itens com status público.
- **RN-02.** Uma atleta com duas modalidades conta nas duas, e o relatório avisa.
- **RN-03.** Só a curadoria baixa relatórios.

## Critérios de aceite

- **CA-01.** Dada uma visitante anônima, quando ela chama uma rota de relatório, então recebe 401; uma atleta recebe 403.
- **CA-02.** Dada uma foto que não carrega, quando a linha do tempo é gerada, então o marco sai sem foto e o arquivo é gerado mesmo assim.

## Princípios da constituição envolvidos

- Artigo 2 (marcos em ordem cronológica, sem ranking), Artigo 5 (só curadoria) e Artigo 6 (bibliotecas gratuitas).
