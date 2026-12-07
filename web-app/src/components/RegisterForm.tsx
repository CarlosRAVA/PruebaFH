import React, { useState } from 'react';
import { AlertCircle, CheckCircle2, UserPlus } from 'lucide-react';
import { ApiError, clientesApi } from '../services/api';
import { useToast } from '../context/ToastContext';
import { PasswordInput } from './PasswordInput';
import {
  ESTADOS_MEXICO,
  validateAdultBirthDate,
  validateCodigoPostal,
  validateCurp,
  validateEmail,
  validateOptionalText,
  validatePersonName,
  validatePhone10,
  validateRequiredText,
  validateRfc,
  validateStrongPassword,
} from '../utils/validators';

interface RegisterFormProps {
  onSuccess?: (correoRegistrado: string) => void;
  compact?: boolean;
}

interface RegisterValues {
  nombre: string;
  segundoNombre: string;
  apellidoPaterno: string;
  apellidoMaterno: string;
  fechaNacimiento: string;
  curp: string;
  rfc: string;
  correoElectronico: string;
  telefonoMovil: string;
  telefonoAlternativo: string;
  ocupacion: string;
  empresa: string;
  ingresoMensual: string;
  calle: string;
  numeroExterior: string;
  numeroInterior: string;
  colonia: string;
  municipio: string;
  codigoPostal: string;
  password: string;
  confirmPassword: string;
}

function validateSingleField(field: keyof RegisterValues, v: RegisterValues): string | null {
  switch (field) {
    case 'nombre':
      return validatePersonName(v.nombre, 'El nombre', true);
    case 'segundoNombre':
      return validatePersonName(v.segundoNombre, 'El segundo nombre', false);
    case 'apellidoPaterno':
      return validatePersonName(v.apellidoPaterno, 'El apellido paterno', true);
    case 'apellidoMaterno':
      return validatePersonName(v.apellidoMaterno, 'El apellido materno', true);
    case 'fechaNacimiento':
      return validateAdultBirthDate(v.fechaNacimiento);
    case 'curp':
      return validateCurp(v.curp);
    case 'rfc':
      return validateRfc(v.rfc);
    case 'correoElectronico':
      return validateEmail(v.correoElectronico) || (v.correoElectronico.trim().length > 100 ? 'Máximo 100 caracteres.' : null);
    case 'telefonoMovil':
      return validatePhone10(v.telefonoMovil, true);
    case 'telefonoAlternativo':
      return validatePhone10(v.telefonoAlternativo, false);
    case 'ocupacion':
      return validateRequiredText(v.ocupacion, 'La ocupación', 100);
    case 'empresa':
      return validateRequiredText(v.empresa, 'La empresa / institución', 100);
    case 'ingresoMensual': {
      const ing = Number(v.ingresoMensual);
      if (!v.ingresoMensual || Number.isNaN(ing) || !Number.isFinite(ing) || ing <= 0) {
        return 'El ingreso mensual debe ser mayor a cero.';
      }
      return null;
    }
    case 'calle':
      return validateRequiredText(v.calle, 'La calle', 100);
    case 'numeroExterior':
      return validateRequiredText(v.numeroExterior, 'El número exterior', 20);
    case 'numeroInterior':
      return validateOptionalText(v.numeroInterior, 'El número interior', 20);
    case 'colonia':
      return validateRequiredText(v.colonia, 'La colonia', 100);
    case 'municipio':
      return validateRequiredText(v.municipio, 'El municipio', 100);
    case 'codigoPostal':
      return validateCodigoPostal(v.codigoPostal);
    case 'password':
      return validateStrongPassword(v.password);
    case 'confirmPassword':
      if (!v.confirmPassword) return 'Confirma tu contraseña.';
      return v.password !== v.confirmPassword ? 'Las contraseñas no coinciden.' : null;
  }
}

export const RegisterForm: React.FC<RegisterFormProps> = ({ onSuccess, compact = false }) => {
  const { showToast } = useToast();

  const [nombre, setNombre] = useState('');
  const [segundoNombre, setSegundoNombre] = useState('');
  const [apellidoPaterno, setApellidoPaterno] = useState('');
  const [apellidoMaterno, setApellidoMaterno] = useState('');
  const [fechaNacimiento, setFechaNacimiento] = useState('');
  const [sexo, setSexo] = useState<'Hombre' | 'Mujer' | 'Otro'>('Hombre');
  const [estadoCivil, setEstadoCivil] = useState('Soltero');
  const [curp, setCurp] = useState('');
  const [rfc, setRfc] = useState('');
  const [correo, setCorreo] = useState('');
  const [telefonoMovil, setTelefonoMovil] = useState('');
  const [telefonoAlternativo, setTelefonoAlternativo] = useState('');
  const [ocupacion, setOcupacion] = useState('');
  const [empresa, setEmpresa] = useState('');
  const [ingresoMensual, setIngresoMensual] = useState('');
  const [calle, setCalle] = useState('');
  const [numeroExterior, setNumeroExterior] = useState('');
  const [numeroInterior, setNumeroInterior] = useState('');
  const [colonia, setColonia] = useState('');
  const [municipio, setMunicipio] = useState('');
  const [estadoId, setEstadoId] = useState<number>(11);
  const [codigoPostal, setCodigoPostal] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');

  const [touched, setTouched] = useState<Record<string, boolean>>({});
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [registeredEmail, setRegisteredEmail] = useState<string | null>(null);

  const currentValues = (overrides: Partial<RegisterValues> = {}): RegisterValues => ({
    nombre,
    segundoNombre,
    apellidoPaterno,
    apellidoMaterno,
    fechaNacimiento,
    curp,
    rfc,
    correoElectronico: correo,
    telefonoMovil,
    telefonoAlternativo,
    ocupacion,
    empresa,
    ingresoMensual,
    calle,
    numeroExterior,
    numeroInterior,
    colonia,
    municipio,
    codigoPostal,
    password,
    confirmPassword,
    ...overrides,
  });

  const applyFieldValidation = (
    field: keyof RegisterValues,
    overrides: Partial<RegisterValues>,
    forceTouch = false
  ) => {
    const val = overrides[field] ?? '';
    const shouldValidate = forceTouch || Boolean(touched[field]) || val.length > 0;
    if (forceTouch) {
      setTouched((prev) => ({ ...prev, [field]: true }));
    }
    if (!shouldValidate) return;

    const snapshot = currentValues(overrides);
    const err = validateSingleField(field, snapshot);
    setFieldErrors((prev) => {
      const next = { ...prev };
      if (err) next[field] = err;
      else delete next[field];

      if (field === 'password' && (touched.confirmPassword || snapshot.confirmPassword.length > 0)) {
        const confErr = validateSingleField('confirmPassword', snapshot);
        if (confErr) next.confirmPassword = confErr;
        else delete next.confirmPassword;
      }
      return next;
    });
  };

  const passwordRules = [
    { ok: password.length >= 8, text: 'Mínimo 8 caracteres' },
    { ok: /[A-Z]/.test(password), text: '1 mayúscula (A-Z)' },
    { ok: /[a-z]/.test(password), text: '1 minúscula (a-z)' },
    { ok: /[0-9]/.test(password), text: '1 número (0-9)' },
    { ok: /[@#$%^&+=!]/.test(password), text: '1 símbolo (@#$%^&+=!)' },
  ];

  const validarTodo = (): boolean => {
    const snapshot = currentValues();
    const errs: Record<string, string> = {};
    const allFields = Object.keys(snapshot) as Array<keyof RegisterValues>;
    const allTouched: Record<string, boolean> = {};

    allFields.forEach((f) => {
      allTouched[f] = true;
      const msg = validateSingleField(f, snapshot);
      if (msg) errs[f] = msg;
    });

    setTouched(allTouched);
    setFieldErrors(errs);
    return Object.keys(errs).length === 0;
  };

  const limpiarFormulario = () => {
    setNombre('');
    setSegundoNombre('');
    setApellidoPaterno('');
    setApellidoMaterno('');
    setFechaNacimiento('');
    setCurp('');
    setRfc('');
    setCorreo('');
    setTelefonoMovil('');
    setTelefonoAlternativo('');
    setOcupacion('');
    setEmpresa('');
    setIngresoMensual('');
    setCalle('');
    setNumeroExterior('');
    setNumeroInterior('');
    setColonia('');
    setMunicipio('');
    setCodigoPostal('');
    setPassword('');
    setConfirmPassword('');
    setTouched({});
    setFieldErrors({});
    setErrorMsg(null);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    if (!validarTodo()) {
      setErrorMsg('Revisa los campos marcados conforme a las reglas de validación.');
      return;
    }

    const correoNormalizado = correo.trim().toLowerCase();
    const telAltClean = telefonoAlternativo.replace(/\D/g, '');

    setIsSubmitting(true);
    try {
      await clientesApi.registrar({
        nombre: nombre.trim(),
        segundoNombre: segundoNombre.trim() || undefined,
        apellidoPaterno: apellidoPaterno.trim(),
        apellidoMaterno: apellidoMaterno.trim(),
        fechaNacimiento,
        curp: curp.trim().toUpperCase(),
        rfc: rfc.trim().toUpperCase(),
        sexo,
        paisNacionalidadId: 1,
        estadoCivil,
        correoElectronico: correoNormalizado,
        telefonoMovil: Number(telefonoMovil.replace(/\D/g, '')),
        telefonoAlternativo: telAltClean ? Number(telAltClean) : undefined,
        ocupacion: ocupacion.trim(),
        empresa: empresa.trim(),
        ingresoMensual: Number(Number(ingresoMensual).toFixed(2)),
        domicilio: {
          calle: calle.trim(),
          numeroExterior: numeroExterior.trim(),
          numeroInterior: numeroInterior.trim() || undefined,
          colonia: colonia.trim(),
          municipio: municipio.trim(),
          estadoId,
          codigoPostal: codigoPostal.trim(),
        },
        password,
      });

      setRegisteredEmail(correoNormalizado);
      showToast('Usuario creado con $1,000.00 MXN iniciales y 2FA activo.', 'success');
      limpiarFormulario();
      onSuccess?.(correoNormalizado);
    } catch (err) {
      if (err instanceof ApiError) {
        setErrorMsg(err.message);
        if (err.errors) {
          const normalized: Record<string, string> = {};
          Object.entries(err.errors).forEach(([k, v]) => {
            const cleanKey = k.startsWith('domicilio.') ? k.replace('domicilio.', '') : k;
            normalized[cleanKey] = v;
          });
          setFieldErrors(normalized);
        }
      } else {
        setErrorMsg('No fue posible completar el registro en este momento.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  if (registeredEmail && !onSuccess) {
    return (
      <div className="result-card result-success">
        <CheckCircle2 size={46} />
        <h3>¡Registro completado!</h3>
        <p>
          Tu usuario <strong>{registeredEmail}</strong> y tu cuenta activa ($1,000.00 MXN) fueron creados.
          Ya puedes iniciar sesión con código OTP a tu correo o Google Authenticator.
        </p>
        <button
          type="button"
          className="btn btn-outline"
          onClick={() => setRegisteredEmail(null)}
        >
          Registrar otro usuario
        </button>
      </div>
    );
  }

  return (
    <form onSubmit={handleSubmit} className={compact ? 'stack-sm' : 'stack-md'} noValidate>
      {registeredEmail && (
        <div className="alert alert-success" role="status">
          <CheckCircle2 size={18} />
          <span>
            Cuenta creada para <strong>{registeredEmail}</strong> ($1,000.00 MXN iniciales). Ya puedes iniciar sesión al lado.
          </span>
        </div>
      )}

      {errorMsg && (
        <div className="alert alert-danger" role="alert">
          <AlertCircle size={18} />
          <span>{errorMsg}</span>
        </div>
      )}

      <h3 className="form-section-title">1. Datos personales</h3>
      <div className="form-grid-2">
        <div className="form-group">
          <label htmlFor="reg-nombre">Nombre *</label>
          <input
            id="reg-nombre"
            maxLength={50}
            className={fieldErrors.nombre ? 'input-invalid' : ''}
            value={nombre}
            onChange={(e) => {
              const v = e.target.value;
              setNombre(v);
              applyFieldValidation('nombre', { nombre: v });
            }}
            onBlur={() => applyFieldValidation('nombre', { nombre }, true)}
            required
          />
          {fieldErrors.nombre && <span className="field-error">{fieldErrors.nombre}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-seg">Segundo nombre (opcional)</label>
          <input
            id="reg-seg"
            maxLength={50}
            className={fieldErrors.segundoNombre ? 'input-invalid' : ''}
            value={segundoNombre}
            onChange={(e) => {
              const v = e.target.value;
              setSegundoNombre(v);
              applyFieldValidation('segundoNombre', { segundoNombre: v });
            }}
            onBlur={() => applyFieldValidation('segundoNombre', { segundoNombre }, true)}
          />
          {fieldErrors.segundoNombre && <span className="field-error">{fieldErrors.segundoNombre}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-ap">Apellido paterno *</label>
          <input
            id="reg-ap"
            maxLength={50}
            className={fieldErrors.apellidoPaterno ? 'input-invalid' : ''}
            value={apellidoPaterno}
            onChange={(e) => {
              const v = e.target.value;
              setApellidoPaterno(v);
              applyFieldValidation('apellidoPaterno', { apellidoPaterno: v });
            }}
            onBlur={() => applyFieldValidation('apellidoPaterno', { apellidoPaterno }, true)}
            required
          />
          {fieldErrors.apellidoPaterno && <span className="field-error">{fieldErrors.apellidoPaterno}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-am">Apellido materno *</label>
          <input
            id="reg-am"
            maxLength={50}
            className={fieldErrors.apellidoMaterno ? 'input-invalid' : ''}
            value={apellidoMaterno}
            onChange={(e) => {
              const v = e.target.value;
              setApellidoMaterno(v);
              applyFieldValidation('apellidoMaterno', { apellidoMaterno: v });
            }}
            onBlur={() => applyFieldValidation('apellidoMaterno', { apellidoMaterno }, true)}
            required
          />
          {fieldErrors.apellidoMaterno && <span className="field-error">{fieldErrors.apellidoMaterno}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-fn">Fecha de nacimiento (18+) *</label>
          <input
            id="reg-fn"
            type="date"
            className={fieldErrors.fechaNacimiento ? 'input-invalid' : ''}
            value={fechaNacimiento}
            onChange={(e) => {
              const v = e.target.value;
              setFechaNacimiento(v);
              applyFieldValidation('fechaNacimiento', { fechaNacimiento: v }, true);
            }}
            onBlur={() => applyFieldValidation('fechaNacimiento', { fechaNacimiento }, true)}
            required
          />
          {fieldErrors.fechaNacimiento && <span className="field-error">{fieldErrors.fechaNacimiento}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-sexo">Sexo *</label>
          <select id="reg-sexo" value={sexo} onChange={(e) => setSexo(e.target.value as 'Hombre' | 'Mujer' | 'Otro')}>
            <option value="Hombre">Hombre</option>
            <option value="Mujer">Mujer</option>
            <option value="Otro">Otro</option>
          </select>
        </div>
        <div className="form-group">
          <label htmlFor="reg-curp">CURP (18 caracteres) *</label>
          <input
            id="reg-curp"
            maxLength={18}
            className={fieldErrors.curp ? 'input-invalid' : ''}
            value={curp}
            onChange={(e) => {
              const v = e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 18);
              setCurp(v);
              applyFieldValidation('curp', { curp: v });
            }}
            onBlur={() => applyFieldValidation('curp', { curp }, true)}
            placeholder="RALC980515HGTMRR01"
            required
          />
          {fieldErrors.curp && <span className="field-error">{fieldErrors.curp}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-rfc">RFC con homoclave *</label>
          <input
            id="reg-rfc"
            maxLength={13}
            className={fieldErrors.rfc ? 'input-invalid' : ''}
            value={rfc}
            onChange={(e) => {
              const v = e.target.value.toUpperCase().replace(/[^A-ZÑ&0-9]/g, '').slice(0, 13);
              setRfc(v);
              applyFieldValidation('rfc', { rfc: v });
            }}
            onBlur={() => applyFieldValidation('rfc', { rfc }, true)}
            placeholder="RALC980515AB1"
            required
          />
          {fieldErrors.rfc && <span className="field-error">{fieldErrors.rfc}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-ec">Estado civil *</label>
          <select id="reg-ec" value={estadoCivil} onChange={(e) => setEstadoCivil(e.target.value)}>
            <option value="Soltero">Soltero(a)</option>
            <option value="Casado">Casado(a)</option>
            <option value="Divorciado">Divorciado(a)</option>
            <option value="Viudo">Viudo(a)</option>
          </select>
        </div>
        <div className="form-group">
          <label htmlFor="reg-tel">Teléfono móvil (10 dígitos) *</label>
          <input
            id="reg-tel"
            inputMode="numeric"
            maxLength={10}
            className={fieldErrors.telefonoMovil ? 'input-invalid' : ''}
            value={telefonoMovil}
            onChange={(e) => {
              const v = e.target.value.replace(/\D/g, '').slice(0, 10);
              setTelefonoMovil(v);
              applyFieldValidation('telefonoMovil', { telefonoMovil: v });
            }}
            onBlur={() => applyFieldValidation('telefonoMovil', { telefonoMovil }, true)}
            placeholder="4181234567"
            required
          />
          {fieldErrors.telefonoMovil && <span className="field-error">{fieldErrors.telefonoMovil}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-tel-alt">Teléfono alternativo (10 dígitos, opcional)</label>
          <input
            id="reg-tel-alt"
            inputMode="numeric"
            maxLength={10}
            className={fieldErrors.telefonoAlternativo ? 'input-invalid' : ''}
            value={telefonoAlternativo}
            onChange={(e) => {
              const v = e.target.value.replace(/\D/g, '').slice(0, 10);
              setTelefonoAlternativo(v);
              applyFieldValidation('telefonoAlternativo', { telefonoAlternativo: v });
            }}
            onBlur={() => applyFieldValidation('telefonoAlternativo', { telefonoAlternativo }, true)}
            placeholder="4187654321"
          />
          {fieldErrors.telefonoAlternativo && <span className="field-error">{fieldErrors.telefonoAlternativo}</span>}
        </div>
      </div>

      <h3 className="form-section-title">2. Datos laborales y domicilio</h3>
      <div className="form-grid-2">
        <div className="form-group">
          <label htmlFor="reg-oc">Ocupación *</label>
          <input
            id="reg-oc"
            maxLength={100}
            className={fieldErrors.ocupacion ? 'input-invalid' : ''}
            value={ocupacion}
            onChange={(e) => {
              const v = e.target.value;
              setOcupacion(v);
              applyFieldValidation('ocupacion', { ocupacion: v });
            }}
            onBlur={() => applyFieldValidation('ocupacion', { ocupacion }, true)}
            required
          />
          {fieldErrors.ocupacion && <span className="field-error">{fieldErrors.ocupacion}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-emp">Empresa / Institución *</label>
          <input
            id="reg-emp"
            maxLength={100}
            className={fieldErrors.empresa ? 'input-invalid' : ''}
            value={empresa}
            onChange={(e) => {
              const v = e.target.value;
              setEmpresa(v);
              applyFieldValidation('empresa', { empresa: v });
            }}
            onBlur={() => applyFieldValidation('empresa', { empresa }, true)}
            required
          />
          {fieldErrors.empresa && <span className="field-error">{fieldErrors.empresa}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-ing">Ingreso mensual (MXN) *</label>
          <input
            id="reg-ing"
            type="number"
            min="1"
            step="0.01"
            className={fieldErrors.ingresoMensual ? 'input-invalid' : ''}
            value={ingresoMensual}
            onChange={(e) => {
              const v = e.target.value;
              setIngresoMensual(v);
              applyFieldValidation('ingresoMensual', { ingresoMensual: v });
            }}
            onBlur={() => applyFieldValidation('ingresoMensual', { ingresoMensual }, true)}
            placeholder="15000"
            required
          />
          {fieldErrors.ingresoMensual && <span className="field-error">{fieldErrors.ingresoMensual}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-cp">Código postal (5 dígitos) *</label>
          <input
            id="reg-cp"
            inputMode="numeric"
            maxLength={5}
            className={fieldErrors.codigoPostal ? 'input-invalid' : ''}
            value={codigoPostal}
            onChange={(e) => {
              const v = e.target.value.replace(/\D/g, '').slice(0, 5);
              setCodigoPostal(v);
              applyFieldValidation('codigoPostal', { codigoPostal: v });
            }}
            onBlur={() => applyFieldValidation('codigoPostal', { codigoPostal }, true)}
            placeholder="37800"
            required
          />
          {fieldErrors.codigoPostal && <span className="field-error">{fieldErrors.codigoPostal}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-calle">Calle *</label>
          <input
            id="reg-calle"
            maxLength={100}
            className={fieldErrors.calle ? 'input-invalid' : ''}
            value={calle}
            onChange={(e) => {
              const v = e.target.value;
              setCalle(v);
              applyFieldValidation('calle', { calle: v });
            }}
            onBlur={() => applyFieldValidation('calle', { calle }, true)}
            required
          />
          {fieldErrors.calle && <span className="field-error">{fieldErrors.calle}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-ext">Número exterior *</label>
          <input
            id="reg-ext"
            maxLength={20}
            className={fieldErrors.numeroExterior ? 'input-invalid' : ''}
            value={numeroExterior}
            onChange={(e) => {
              const v = e.target.value;
              setNumeroExterior(v);
              applyFieldValidation('numeroExterior', { numeroExterior: v });
            }}
            onBlur={() => applyFieldValidation('numeroExterior', { numeroExterior }, true)}
            required
          />
          {fieldErrors.numeroExterior && <span className="field-error">{fieldErrors.numeroExterior}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-int">Número interior (opcional)</label>
          <input
            id="reg-int"
            maxLength={20}
            className={fieldErrors.numeroInterior ? 'input-invalid' : ''}
            value={numeroInterior}
            onChange={(e) => {
              const v = e.target.value;
              setNumeroInterior(v);
              applyFieldValidation('numeroInterior', { numeroInterior: v });
            }}
            onBlur={() => applyFieldValidation('numeroInterior', { numeroInterior }, true)}
          />
          {fieldErrors.numeroInterior && <span className="field-error">{fieldErrors.numeroInterior}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-col">Colonia *</label>
          <input
            id="reg-col"
            maxLength={100}
            className={fieldErrors.colonia ? 'input-invalid' : ''}
            value={colonia}
            onChange={(e) => {
              const v = e.target.value;
              setColonia(v);
              applyFieldValidation('colonia', { colonia: v });
            }}
            onBlur={() => applyFieldValidation('colonia', { colonia }, true)}
            required
          />
          {fieldErrors.colonia && <span className="field-error">{fieldErrors.colonia}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-mun">Municipio *</label>
          <input
            id="reg-mun"
            maxLength={100}
            className={fieldErrors.municipio ? 'input-invalid' : ''}
            value={municipio}
            onChange={(e) => {
              const v = e.target.value;
              setMunicipio(v);
              applyFieldValidation('municipio', { municipio: v });
            }}
            onBlur={() => applyFieldValidation('municipio', { municipio }, true)}
            required
          />
          {fieldErrors.municipio && <span className="field-error">{fieldErrors.municipio}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-edo">Estado *</label>
          <select id="reg-edo" value={estadoId} onChange={(e) => setEstadoId(Number(e.target.value))}>
            {ESTADOS_MEXICO.map((edo) => (
              <option key={edo.id} value={edo.id}>
                {edo.nombre}
              </option>
            ))}
          </select>
        </div>
      </div>

      <h3 className="form-section-title">3. Credenciales de acceso</h3>
      <div className="form-grid-2">
        <div className="form-group" style={{ gridColumn: '1 / -1' }}>
          <label htmlFor="reg-correo">Correo electrónico *</label>
          <input
            id="reg-correo"
            type="email"
            maxLength={100}
            className={fieldErrors.correoElectronico ? 'input-invalid' : ''}
            value={correo}
            onChange={(e) => {
              const v = e.target.value;
              setCorreo(v);
              applyFieldValidation('correoElectronico', { correoElectronico: v });
            }}
            onBlur={() => applyFieldValidation('correoElectronico', { correoElectronico: correo }, true)}
            placeholder="usuario@empresa.com"
            required
          />
          {fieldErrors.correoElectronico && <span className="field-error">{fieldErrors.correoElectronico}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-pw">Contraseña segura *</label>
          <PasswordInput
            id="reg-pw"
            className={fieldErrors.password ? 'input-invalid' : ''}
            value={password}
            onChange={(v) => {
              setPassword(v);
              applyFieldValidation('password', { password: v });
            }}
            onBlur={() => applyFieldValidation('password', { password }, true)}
            autoComplete="new-password"
            required
          />
          {fieldErrors.password && <span className="field-error">{fieldErrors.password}</span>}
        </div>
        <div className="form-group">
          <label htmlFor="reg-pw2">Confirmar contraseña *</label>
          <PasswordInput
            id="reg-pw2"
            className={fieldErrors.confirmPassword ? 'input-invalid' : ''}
            value={confirmPassword}
            onChange={(v) => {
              setConfirmPassword(v);
              applyFieldValidation('confirmPassword', { confirmPassword: v });
            }}
            onBlur={() => applyFieldValidation('confirmPassword', { confirmPassword }, true)}
            autoComplete="new-password"
            required
          />
          {fieldErrors.confirmPassword && <span className="field-error">{fieldErrors.confirmPassword}</span>}
        </div>
      </div>

      <div className="pw-checklist" aria-label="Requisitos de contraseña">
        {passwordRules.map((rule) => (
          <span key={rule.text} className={`pw-rule ${rule.ok ? 'ok' : ''}`}>
            {rule.ok ? '✓' : '•'} {rule.text}
          </span>
        ))}
      </div>

      <button type="submit" className="btn btn-primary full-width" disabled={isSubmitting}>
        <UserPlus size={17} />
        <span>{isSubmitting ? 'Registrando usuario...' : 'Registrar nuevo usuario'}</span>
      </button>
    </form>
  );
};
