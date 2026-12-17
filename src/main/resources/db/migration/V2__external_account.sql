-- Conta "externa": origem dos depósitos (e destino de saques).
-- Representa o mundo fora do sistema, por isso pode ficar negativa:
-- um saldo de -R$ 100,00 aqui significa que entraram R$ 100,00 na carteira.
-- O id é fixo para a aplicação saber onde ela está sem precisar procurar.
insert into accounts (id, owner, balance, allow_negative)
values ('00000000-0000-0000-0000-000000000001', 'EXTERNAL', 0, true);
