import { LogOut } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import { mapApiError } from '../../../shared/api/client';
import { Button, InlineError } from '../../../shared/ui';
import { useLogout } from '../hooks';

export function SignOutButton() {
  const navigate = useNavigate();
  const logout = useLogout();
  return (
    <>
      {logout.isError && (
        <InlineError>{mapApiError(logout.error).message}</InlineError>
      )}
      <Button
        variant="ghost"
        size="sm"
        className="justify-self-start"
        isLoading={logout.isPending}
        onClick={() =>
          logout.mutate(undefined, { onSuccess: () => navigate('/signin') })
        }
      >
        <LogOut className="h-4 w-4" aria-hidden="true" />
        Sign out
      </Button>
    </>
  );
}
