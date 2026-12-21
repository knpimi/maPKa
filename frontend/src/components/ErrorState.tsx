import './FeedbackStates.css'

export interface ErrorStateProps {
    title?: string
    message: string
    onRetry?: () => void
}

export function ErrorState({
                               title = 'Something went wrong',
                               message,
                               onRetry,
                           }: ErrorStateProps) {
    return (
        <div className="feedback-state feedback-state--error" role="alert">
            <h2 className="feedback-state__title">{title}</h2>
            <p className="feedback_state__message">{message}</p>
            {onRetry ? (
                <button type="button" className="feedback-state__retry" onClick={onRetry}>
                    Try again
                </button>
            ) : null}
        </div>
    )
}