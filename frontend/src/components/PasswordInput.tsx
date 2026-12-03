
import { useId, useState } from 'react'
import { Eye, EyeOff } from 'lucide-react'

interface PasswordInputProps {
  label: string
  value: string
  onChange: (value: string) => void
  autoComplete?: 'current-password' | 'new-password'
  disabled?: boolean
  required?: boolean
  minLength?: number
  maxLength?: number
}

export default function PasswordInput({
  label,
  value,
  onChange,
  autoComplete = 'current-password',
  disabled = false,
  required = true,
  minLength,
  maxLength = 72,
}: PasswordInputProps) {
  const id = useId()
  const [visible, setVisible] = useState(false)

  return (
    <div className="space-y-1.5">
      <label
        htmlFor={id}
        className="block text-sm font-medium text-gray-300"
      >
        {label}
      </label>

      <div className="relative">
        <input
          id={id}
          type={visible ? 'text' : 'password'}
          value={value}
          onChange={(event) => onChange(event.target.value)}
          autoComplete={autoComplete}
          disabled={disabled}
          required={required}
          minLength={minLength}
          maxLength={maxLength}
          spellCheck={false}
          className="w-full rounded-lg border border-white/10 bg-[#121a24] px-3 py-2.5 pr-12 text-sm text-white outline-none transition focus:border-lime-400 disabled:opacity-50"
        />

        <button
          type="button"
          disabled={disabled}
          onClick={() => setVisible((value) => !value)}
          aria-label={
            visible
              ? 'Masquer le mot de passe'
              : 'Afficher le mot de passe'
          }
          aria-pressed={visible}
          className="absolute inset-y-0 right-0 flex items-center px-3 text-gray-400 transition hover:text-lime-400"
        >
          {visible
            ? <EyeOff size={18} />
            : <Eye size={18} />
          }
        </button>
      </div>
    </div>
  )
}
