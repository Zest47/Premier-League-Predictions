
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'

interface Props {
  title: string
  description: string
  children: ReactNode
}

export default function AccountFormLayout({
  title,
  description,
  children,
}: Props) {
  return (
    <div className="flex min-h-screen items-center justify-center bg-[#0c1118] px-4 py-10 text-white">
      <div className="w-full max-w-md rounded-2xl border border-white/10 bg-[#19232e] p-8 shadow-xl">

        <div className="mb-6 flex justify-center">
          <div className="rounded-xl bg-lime-400 p-4 text-2xl font-black text-black">
            PL
          </div>
        </div>

        <h1 className="mb-2 text-center text-2xl font-bold">
          {title}
        </h1>

        <p className="mb-8 text-center text-sm text-gray-400">
          {description}
        </p>

        {children}

        <div className="mt-6 text-center">
          <Link
            to="/login"
            className="text-sm font-medium text-lime-400 hover:underline"
          >
            Retour à la connexion
          </Link>
        </div>
      </div>
    </div>
  )
}
