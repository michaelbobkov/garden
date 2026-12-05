import { Alert, Checkbox, Dialog, RadioGroup, Text } from '@gravity-ui/uikit';
import { useState } from 'react';
import type { Action, ActionKind, RunCommand } from '../../api/schemas';

const TARGET_KIND: Record<RunCommand, ActionKind> = {
  build: 'Build',
  deploy: 'Deploy',
  test: 'Test',
};
const COMMANDS: RunCommand[] = ['build', 'deploy', 'test'];
const MAX_ACTIONS = 20;

export interface RunDialogProps {
  open: boolean;
  actions: readonly Action[];
  onClose: () => void;
  onSubmit: (command: RunCommand, names: string[]) => Promise<void>;
}

export function RunDialog({ open, actions, onClose, onSubmit }: RunDialogProps) {
  const [command, setCommand] = useState<RunCommand>('deploy');
  const [selected, setSelected] = useState<ReadonlySet<string>>(new Set());
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const candidates = actions
    .filter((a) => a.kind === TARGET_KIND[command] && !a.disabled)
    .map((a) => a.name)
    .sort();

  const changeCommand = (value: string) => {
    const next = COMMANDS.find((c) => c === value);
    if (next === undefined) return;
    setCommand(next);
    setSelected(new Set());
    setError(null);
  };

  const toggle = (name: string, checked: boolean) => {
    setSelected((prev) => {
      const next = new Set(prev);
      if (checked) next.add(name);
      else next.delete(name);
      return next;
    });
  };

  const submit = async () => {
    setSubmitting(true);
    setError(null);
    try {
      await onSubmit(command, [...selected].sort());
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not start the run');
    } finally {
      setSubmitting(false);
    }
  };

  const tooMany = selected.size > MAX_ACTIONS;

  return (
    <Dialog
      open={open}
      onOpenChange={(next) => {
        if (!next) onClose();
      }}
      maxWidth="s"
      aria-labelledby="run-dialog-title"
    >
      <Dialog.Header caption="New run" id="run-dialog-title" />
      <Dialog.Body>
        <div className="run-dialog">
          <RadioGroup
            name="command"
            aria-label="Command"
            direction="horizontal"
            value={command}
            onUpdate={changeCommand}
            options={COMMANDS.map((c) => ({ value: c, content: c }))}
          />
          {candidates.length === 0 ? (
            <Text color="secondary">No enabled actions of this kind.</Text>
          ) : (
            <fieldset className="run-dialog__actions">
              <legend>Actions</legend>
              {candidates.map((name) => (
                <Checkbox
                  key={name}
                  content={name}
                  checked={selected.has(name)}
                  onUpdate={(checked) => {
                    toggle(name, checked);
                  }}
                />
              ))}
            </fieldset>
          )}
          {tooMany && <Text color="danger">At most {MAX_ACTIONS} actions per run.</Text>}
          {error !== null && <Alert theme="danger" title="Run not started" message={error} />}
        </div>
      </Dialog.Body>
      <Dialog.Footer
        textButtonApply="Start"
        textButtonCancel="Cancel"
        loading={submitting}
        propsButtonApply={{ disabled: selected.size === 0 || tooMany }}
        onClickButtonApply={() => void submit()}
        onClickButtonCancel={onClose}
      />
    </Dialog>
  );
}
