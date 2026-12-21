import "./FeedbackStates.css";

export interface LoadingStateProps {
  message?: string;
}

export function LoadingState({ message = "Loading..." }: LoadingStateProps) {
  return (
    <div
      className="feedback-state feedback-state--loading"
      role="status"
      aria-live="polite"
    >
      <span className="feedback-spinner" aria-hidden="true" />
      <p>{message}</p>
    </div>
  );
}
