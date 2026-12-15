import { useEffect } from 'react';
import { BrowserRouter, useNavigate } from 'react-router-dom';
import { AppRoutes } from './router';
import { setAuthNavigator } from '@/lib/auth';
import { UiToaster } from '@/components/ui';

function AuthNavBridge() {
  const navigate = useNavigate();
  useEffect(() => {
    setAuthNavigator(url => navigate(url));
  }, [navigate]);
  return null;
}

export function App() {
  return (
    <BrowserRouter>
      <AuthNavBridge />
      <UiToaster />
      <AppRoutes />
    </BrowserRouter>
  );
}
