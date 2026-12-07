import React, { useRef } from 'react';

interface OtpCodeInputProps {
  id?: string;
  value: string;
  onChange: (value: string) => void;
  disabled?: boolean;
  ariaLabel?: string;
}

export const OtpCodeInput: React.FC<OtpCodeInputProps> = ({
  id = 'codigoOtp',
  value,
  onChange,
  disabled = false,
  ariaLabel = 'Código de 6 dígitos de Google Authenticator',
}) => {
  const refs = useRef<Array<HTMLInputElement | null>>([]);
  const digits = Array.from({ length: 6 }, (_, i) => value[i] || '');

  const updateAt = (index: number, raw: string) => {
    const clean = raw.replace(/\D/g, '');
    if (!clean) {
      const next = digits.slice();
      next[index] = '';
      onChange(next.join(''));
      return;
    }
    if (clean.length > 1) {
      const pasted = clean.slice(0, 6);
      onChange(pasted);
      const nextIndex = Math.min(5, pasted.length - 1);
      refs.current[nextIndex]?.focus();
      return;
    }
    const next = digits.slice();
    next[index] = clean[0];
    onChange(next.join('').slice(0, 6));
    if (index < 5) {
      refs.current[index + 1]?.focus();
    }
  };

  const handleKeyDown = (index: number, e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'Backspace' && !digits[index] && index > 0) {
      refs.current[index - 1]?.focus();
    } else if (e.key === 'ArrowLeft' && index > 0) {
      refs.current[index - 1]?.focus();
    } else if (e.key === 'ArrowRight' && index < 5) {
      refs.current[index + 1]?.focus();
    }
  };

  const handlePaste = (e: React.ClipboardEvent<HTMLInputElement>) => {
    e.preventDefault();
    const pasted = e.clipboardData.getData('text').replace(/\D/g, '').slice(0, 6);
    if (pasted) {
      onChange(pasted);
      refs.current[Math.min(5, pasted.length - 1)]?.focus();
    }
  };

  return (
    <div className="otp-slots-wrapper">
      {/* Input oculto accesible para compatibilidad con lectores de pantalla y formularios */}
      <input
        id={id}
        aria-label={ariaLabel}
        className="sr-only-input"
        type="text"
        inputMode="numeric"
        maxLength={6}
        value={value}
        disabled={disabled}
        onChange={(e) => onChange(e.target.value.replace(/\D/g, '').slice(0, 6))}
      />
      <div className="otp-slots" role="group" aria-label="Casillas de verificación OTP">
        {digits.map((digit, index) => (
          <input
            key={index}
            ref={(el) => {
              refs.current[index] = el;
            }}
            type="text"
            inputMode="numeric"
            autoComplete={index === 0 ? 'one-time-code' : 'off'}
            maxLength={6}
            value={digit}
            disabled={disabled}
            aria-label={`Dígito ${index + 1} de 6`}
            className={`otp-slot ${digit ? 'filled' : ''}`}
            onChange={(e) => updateAt(index, e.target.value)}
            onKeyDown={(e) => handleKeyDown(index, e)}
            onPaste={handlePaste}
          />
        ))}
      </div>
    </div>
  );
};
