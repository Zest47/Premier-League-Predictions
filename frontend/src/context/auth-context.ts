
import { createContext } from 'react'
import type { AuthUser, LoginRequest } from '../types/api'

export interface AuthContextType {
  user: AuthUser | null
  isLoading: boolean
  login: (credentials: LoginRequest) => Promise<void>
  logout: () => Promise<void>
}

export const AuthContext = createContext<AuthContextType | undefined>(
  undefined
)
