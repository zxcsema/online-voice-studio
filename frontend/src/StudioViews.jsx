import React from "react";

const statuses = {
    SUBMITTED: "На рассмотрении",
    ACCEPTED: "Выбран исполнитель",
    REJECTED: "Не выбрана",
};

function Status({ value }) {
    return <span className={"status " + value.toLowerCase()}>{statuses[value]}</span>;
}

function fields(event) {
    event.preventDefault();
    return Object.fromEntries(new FormData(event.currentTarget));
}

export function MyApplications({ applications }) {
    if (applications.length === 0) {
        return <Empty title="Заявок пока нет">Выберите роль во вкладке «Открытые пробы».</Empty>;
    }
    return (
        <div className="casting-list">
            {applications.map(application => (
                <article className="card" key={application.projectId}>
                    <div className="card-heading">
                        <div>
                            <p className="caption">{application.projectTitle}</p>
                            <h3>{application.role}</h3>
                        </div>
                        <Status value={application.status} />
                    </div>
                    <p className="card-description">{application.message}</p>
                </article>
            ))}
        </div>
    );
}

export function ProjectForm({ project, busy, onSave }) {
    return (
        <form className="editor-form" onSubmit={event => onSave(fields(event))}>
            <label>
                Название
                <input name="title" maxLength="200" defaultValue={project.title} required />
            </label>
            <label>
                Описание
                <textarea name="description" rows="3" defaultValue={project.description} />
            </label>
            <div className="actions">
                <button className="primary" disabled={busy}>
                    Сохранить
                </button>
            </div>
        </form>
    );
}

export function CastingPanel({ casting }) {
    return (
        <>
            <div className="card-heading">
                <h3>{casting.role}</h3>
            </div>
            <p className="muted card-description">{casting.brief}</p>
            <h4>Заявки</h4>
            {casting.applications.length === 0 && <p className="muted">Пока заявок нет.</p>}
            <div className="candidate-list">
                {casting.applications.map(candidate => (
                    <article className="candidate" key={candidate.id}>
                        <div className="card-heading">
                            <strong>{candidate.candidate}</strong>
                            <Status value={candidate.status} />
                        </div>
                        <p>{candidate.message}</p>
                    </article>
                ))}
            </div>
        </>
    );
}

function Empty({ title, children }) {
    return (
        <div className="empty">
            <span className="empty-icon" aria-hidden="true">
                <i></i>
                <i></i>
                <i></i>
            </span>
            <h3>{title}</h3>
            <p className="muted">{children}</p>
        </div>
    );
}
