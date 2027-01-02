import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { createIdempotencyKey, mapApiError } from '../../../shared/api/client';
import { Button, InlineError } from '../../../shared/ui';
import { useCreateProject } from '../hooks';

export function SampleProjectButton({ disabled }: { disabled?: boolean }) {
  const navigate = useNavigate();
  const create = useCreateProject();
  const [key] = useState(createIdempotencyKey);

  return (
    <>
      <Button
        variant="secondary"
        disabled={disabled}
        isLoading={create.isPending}
        onClick={() =>
          create.mutate(
            { data: { sample: true }, key },
            { onSuccess: ({ project }) => navigate(`/projects/${project.id}`) },
          )
        }
      >
        Use the sample project
      </Button>
      {create.isError && (
        <InlineError>{mapApiError(create.error).message}</InlineError>
      )}
    </>
  );
}
