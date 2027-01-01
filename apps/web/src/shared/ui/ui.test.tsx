import { fireEvent, render, screen } from '@testing-library/react';
import { FolderOpen } from 'lucide-react';
import { describe, expect, it, vi } from 'vitest';
import {
  Button,
  Card,
  ConfirmDialog,
  EmptyState,
  EvidenceBadge,
  StatusBadge,
} from './index';

describe('shared/ui primitives (A0-02)', () => {
  it('Button defaults to type=button and disables interaction while loading', () => {
    const onClick = vi.fn();
    render(
      <Button isLoading onClick={onClick}>
        Approve
      </Button>,
    );

    const button = screen.getByRole('button', { name: 'Approve' });
    expect(button).toHaveAttribute('type', 'button');
    expect(button).toBeDisabled();
    expect(button).toHaveAttribute('aria-busy', 'true');

    fireEvent.click(button);
    expect(onClick).not.toHaveBeenCalled();
  });

  it('Card renders title, description, action, body, and footer', () => {
    render(
      <Card
        title="Work Contract"
        description="v2 awaiting approval"
        action={<Button size="sm">Edit</Button>}
        footer={<span>Budget cap $2.00</span>}
      >
        <p>Add email validation</p>
      </Card>,
    );

    expect(
      screen.getByRole('heading', { level: 2, name: 'Work Contract' }),
    ).toBeInTheDocument();
    expect(screen.getByText('v2 awaiting approval')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Edit' })).toBeInTheDocument();
    expect(screen.getByText('Add email validation')).toBeInTheDocument();
    expect(screen.getByText('Budget cap $2.00')).toBeInTheDocument();
  });

  it('ConfirmDialog handles open/close, confirm, Escape, and pending lock', () => {
    const onConfirm = vi.fn();
    const onCancel = vi.fn();

    const { rerender } = render(
      <ConfirmDialog
        open={false}
        title="Stop all employees?"
        description="Running tasks will pause."
        onConfirm={onConfirm}
        onCancel={onCancel}
      />,
    );
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    rerender(
      <ConfirmDialog
        open
        title="Stop all employees?"
        description="Running tasks will pause."
        confirmLabel="Stop all"
        variant="danger"
        onConfirm={onConfirm}
        onCancel={onCancel}
      />,
    );
    expect(screen.getByRole('dialog')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Stop all' }));
    expect(onConfirm).toHaveBeenCalledTimes(1);

    fireEvent.keyDown(window, { key: 'Escape' });
    expect(onCancel).toHaveBeenCalledTimes(1);

    rerender(
      <ConfirmDialog
        open
        isPending
        title="Stop all employees?"
        description="Running tasks will pause."
        onConfirm={onConfirm}
        onCancel={onCancel}
      />,
    );
    fireEvent.keyDown(window, { key: 'Escape' });
    expect(onCancel).toHaveBeenCalledTimes(1);
  });

  it('ConfirmDialog takes focus, then gives it back', () => {
    const noop = vi.fn();
    const dialog = (open: boolean) => (
      <>
        <button type="button">Open</button>
        <ConfirmDialog
          open={open}
          title="Merge?"
          description="This cannot be undone here."
          onConfirm={noop}
          onCancel={noop}
        />
      </>
    );
    const { rerender } = render(dialog(false));
    const opener = screen.getByRole('button', { name: 'Open' });
    opener.focus();
    rerender(dialog(true));
    expect(screen.getByRole('dialog')).toHaveFocus();
    rerender(dialog(false));
    expect(opener).toHaveFocus();
  });

  it('EmptyState displays title, explanation, and next action', () => {
    render(
      <EmptyState
        icon={<FolderOpen className="h-5 w-5" />}
        title="No tasks yet"
        description="Describe a task to draft your first Work Contract."
        action={<Button>Create task</Button>}
      />,
    );

    expect(
      screen.getByRole('heading', { level: 3, name: 'No tasks yet' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: 'Create task' }),
    ).toBeInTheDocument();
  });

  it('StatusBadge renders explicit text and tone', () => {
    render(<StatusBadge label="not run" tone="neutral" />);
    const text = screen.getByText('not run');
    expect(text).toBeInTheDocument();
    expect(text.parentElement).toHaveAttribute('data-tone', 'neutral');
  });

  it('EvidenceBadge renders Proven, Checked, Not verified with icons and escaped reason', () => {
    const rawReason = '<script>alert(1)</script> Manual judgement needed';
    render(
      <div>
        <EvidenceBadge label="proven" />
        <EvidenceBadge label="checked" />
        <EvidenceBadge label="not_verified" reason={rawReason} />
      </div>,
    );

    expect(screen.getByText('Proven')).toBeInTheDocument();
    expect(screen.getByText('Checked')).toBeInTheDocument();
    expect(screen.getByText('Not verified')).toBeInTheDocument();
    expect(screen.getByText(rawReason)).toBeInTheDocument();
    expect(document.querySelector('script')).toBeNull();
  });
});