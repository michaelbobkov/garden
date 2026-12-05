import { Text } from '@gravity-ui/uikit';

export interface RunLogProps {
  text: string;
  truncated: boolean;
}

/** Log output is untrusted: it is only ever rendered as a text node (threat I4). */
export function RunLog({ text, truncated }: RunLogProps) {
  return (
    <div className="run-log">
      {truncated && (
        <Text color="secondary" as="div">
          Log truncated: showing the most recent output only.
        </Text>
      )}
      <pre className="run-log__text" aria-label="Run log">
        {text}
      </pre>
    </div>
  );
}
