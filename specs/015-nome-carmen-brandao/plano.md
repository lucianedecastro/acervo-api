# 015 — Novo nome: Acervo Carmen Brandão: plano técnico

## Abordagem

Busca de todas as ocorrências do nome antigo nos dois repositórios, classificando cada uma em "troca", "fica de propósito" (fontes de época, prefixo do hash, classes CSS internas) ou "dado no banco" (fora do escopo). Depois, troca coordenada em API e site.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| Manter o prefixo do hash do selo, com comentário explicando | Trocar o prefixo | Quebraria a verificação dos selos já gravados na Amoy. |
| Manter classes CSS `acl-*` | Renomear | São internas e não aparecem para ninguém. |
| 301 em `vercel.json` para a página e as imagens | Só `<Navigate>` na SPA | Preserva a indexação e os links compartilhados. |
| Marca d'água trocada na camada do Cloudinary aplicada pela URL | Reprocessar as fotos | Nenhum dado do banco muda; a troca é imediata. |
| Marca d'água v2 com contorno escuro e opacidade maior | Só a versão branca | A branca sumia em fotos claras. |
| Abertura guardada no `localStorage` com versão na chave | Cookie | Sem rastreamento e fácil de reapresentar numa versão futura. |
| Menu sanduíche abaixo de 1280 px | Diminuir a fonte | O nome novo é mais longo e quebrava a linha. |

## Estratégia de testes

- `RelatorioExportTest` e conferência visual dos PDFs (monograma CB e nome novo).
- Navegador: cabeçalho em 1440, 1280 e 1100 px, celular, rodapé e o redirecionamento.

## Ordem de entrega

API (acervo-api#23) e depois o site (acervo-front#38 a #42). Depois do deploy: conferir o nome do remetente de e-mail no Render.
