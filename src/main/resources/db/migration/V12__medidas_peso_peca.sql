ALTER TABLE pecas ADD COLUMN altura_cm NUMERIC(6, 2);
ALTER TABLE pecas ADD COLUMN largura_cm NUMERIC(6, 2);
ALTER TABLE pecas ADD COLUMN profundidade_cm NUMERIC(6, 2);
ALTER TABLE pecas ADD COLUMN peso_gramas INTEGER;

ALTER TABLE pecas ADD CONSTRAINT ck_pecas_altura_cm CHECK (altura_cm IS NULL OR (altura_cm >= 0.1 AND altura_cm <= 500));
ALTER TABLE pecas ADD CONSTRAINT ck_pecas_largura_cm CHECK (largura_cm IS NULL OR (largura_cm >= 0.1 AND largura_cm <= 500));
ALTER TABLE pecas ADD CONSTRAINT ck_pecas_profundidade_cm CHECK (profundidade_cm IS NULL OR (profundidade_cm >= 0.1 AND profundidade_cm <= 500));
ALTER TABLE pecas ADD CONSTRAINT ck_pecas_peso_gramas CHECK (peso_gramas IS NULL OR (peso_gramas >= 1 AND peso_gramas <= 100000));
