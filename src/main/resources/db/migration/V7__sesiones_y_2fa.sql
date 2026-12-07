ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS intentos_fallidos INTEGER NOT NULL DEFAULT 0;
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS bloqueado_hasta TIMESTAMP;
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS doble_factor_habilitado BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS totp_secret VARCHAR(64);
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS totp_confirmado BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS ultimo_paso_totp BIGINT;

CREATE TABLE IF NOT EXISTS sesiones_usuario (
    id BIGSERIAL PRIMARY KEY,
    usuario_id BIGINT NOT NULL,
    session_id VARCHAR(64) NOT NULL UNIQUE,
    plataforma VARCHAR(30) NOT NULL,
    dispositivo VARCHAR(150),
    activa BOOLEAN NOT NULL DEFAULT TRUE,
    fecha_inicio TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_expiracion TIMESTAMP NOT NULL,
    fecha_cierre TIMESTAMP,
    motivo_cierre VARCHAR(100),
    CONSTRAINT fk_sesion_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios (id)
);

CREATE TABLE IF NOT EXISTS codigos_2fa (
    id BIGSERIAL PRIMARY KEY,
    desafio_id VARCHAR(64) NOT NULL UNIQUE,
    usuario_id BIGINT NOT NULL,
    codigo_hash VARCHAR(255),
    plataforma VARCHAR(30) NOT NULL,
    dispositivo VARCHAR(150),
    intentos_fallidos INTEGER NOT NULL DEFAULT 0,
    usado BOOLEAN NOT NULL DEFAULT FALSE,
    bloqueado BOOLEAN NOT NULL DEFAULT FALSE,
    fecha_creacion TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_expiracion TIMESTAMP NOT NULL,
    fecha_uso TIMESTAMP,
    CONSTRAINT fk_codigo2fa_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios (id)
);

CREATE TABLE IF NOT EXISTS codigos_recuperacion_2fa (
    id BIGSERIAL PRIMARY KEY,
    usuario_id BIGINT NOT NULL,
    codigo_hash VARCHAR(255) NOT NULL,
    usado BOOLEAN NOT NULL DEFAULT FALSE,
    fecha_creacion TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_uso TIMESTAMP,
    CONSTRAINT fk_recuperacion2fa_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios (id)
);

CREATE INDEX IF NOT EXISTS idx_sesiones_usuario_activa ON sesiones_usuario(usuario_id, activa);
CREATE INDEX IF NOT EXISTS idx_sesiones_session_id ON sesiones_usuario(session_id);
CREATE INDEX IF NOT EXISTS idx_codigos2fa_desafio ON codigos_2fa(desafio_id);
CREATE INDEX IF NOT EXISTS idx_codigos2fa_usuario_fecha ON codigos_2fa(usuario_id, fecha_creacion);
