// Context quản lý trạng thái đăng nhập dùng chung cho cả Cổng Khách Hàng và Cổng Quản Trị.
// Lưu JWT Access Token ngắn hạn trong sessionStorage (tự xóa khi đóng tab trình duyệt).
import {
  createContext,
  useContext,
  useEffect,
  useState,
  type ReactNode,
} from "react";
import {
  AUTH_TOKEN_STORAGE_KEY,
  fetchMeApi,
  loginApi,
  type AuthenticatedPrincipal,
  type LoginRequest,
} from "../api/client";

interface AuthContextValue {
  token: string | null;
  user: AuthenticatedPrincipal | null;
  isLoadingSession: boolean;
  login: (credentials: LoginRequest) => Promise<AuthenticatedPrincipal>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState<string | null>(() =>
    sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY),
  );
  const [user, setUser] = useState<AuthenticatedPrincipal | null>(null);
  const [isLoadingSession, setIsLoadingSession] = useState<boolean>(
    Boolean(token),
  );

  // Khi người dùng tải lại trang (F5), gọi GET /api/v1/auth/me để xác thực lại token còn hạn hay không.
  useEffect(() => {
    if (!token) {
      setUser(null);
      setIsLoadingSession(false);
      return;
    }

    let cancelled = false;
    setIsLoadingSession(true);
    fetchMeApi()
      .then((principal) => {
        if (!cancelled) setUser(principal);
      })
      .catch(() => {
        // Tự động xóa token nếu đã hết hạn hoặc không hợp lệ.
        if (!cancelled) {
          sessionStorage.removeItem(AUTH_TOKEN_STORAGE_KEY);
          setToken(null);
          setUser(null);
        }
      })
      .finally(() => {
        if (!cancelled) setIsLoadingSession(false);
      });

    return () => {
      cancelled = true;
    };
  }, [token]);

  async function login(
    credentials: LoginRequest,
  ): Promise<AuthenticatedPrincipal> {
    const response = await loginApi(credentials);
    sessionStorage.setItem(AUTH_TOKEN_STORAGE_KEY, response.accessToken);
    setToken(response.accessToken);
    setUser(response.user);
    return response.user;
  }

  function logout() {
    sessionStorage.removeItem(AUTH_TOKEN_STORAGE_KEY);
    setToken(null);
    setUser(null);
  }

  return (
    <AuthContext.Provider
      value={{ token, user, isLoadingSession, login, logout }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used within an AuthProvider.");
  }
  return context;
}
