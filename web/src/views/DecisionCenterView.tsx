import React, { useState } from 'react';
import { Sparkles, CheckSquare, Plus, Trash2, ShieldCheck, HelpCircle, AlertCircle, RefreshCw } from 'lucide-react';

interface QuestionItem {
  id: string;
  type: 'noul' | 'choice' | 'score';
  promptText: string;
  choiceCriteriaStr?: string;
  scoreCriteriaStr?: string;
}

export const DecisionCenterView: React.FC<{
  onOpenMobileMenu: () => void;
  accentColor: string;
  accentBright: string;
}> = ({ onOpenMobileMenu, accentColor, accentBright }) => {
  const [inputContext, setInputContext] = useState(
    'Project proposal: Building a zero-cost multi-AI personal operating system with offline-first capabilities, secure Firebase auth, and Gemini AI integration.'
  );

  const [questions, setQuestions] = useState<QuestionItem[]>([
    {
      id: 'q1',
      type: 'noul',
      promptText: 'Is this project architecturally sound and production-ready for zero-cost execution?',
    },
    {
      id: 'q2',
      type: 'choice',
      promptText: 'What primary development priority should be emphasized next?',
      choiceCriteriaStr: 'security: Advanced Zero-Trust Security, performance: UI Spring Animation Polish, expansion: Multi-Platform Cloud Sync',
    },
    {
      id: 'q3',
      type: 'score',
      promptText: 'Rate the technical robustness and code quality on a 0 to 4 scale.',
      scoreCriteriaStr: 'Needs major refactoring, Acceptable prototype, Solid production quality, Exceptional engineering standard, Masterpiece enterprise grade',
    },
  ]);

  const [newQuestionType, setNewQuestionType] = useState<'noul' | 'choice' | 'score'>('noul');
  const [newPromptText, setNewPromptText] = useState('');
  const [newCriteriaText, setNewCriteriaText] = useState('');

  const [loading, setLoading] = useState(false);
  const [evaluationResult, setEvaluationResult] = useState<any>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const handleAddQuestion = () => {
    if (!newPromptText.trim()) return;
    const id = `q_${Date.now()}`;
    const q: QuestionItem = {
      id,
      type: newQuestionType,
      promptText: newPromptText.trim(),
    };
    if (newQuestionType === 'choice') {
      q.choiceCriteriaStr = newCriteriaText.trim() || 'optionA: Primary Choice, optionB: Secondary Choice';
    } else if (newQuestionType === 'score') {
      q.scoreCriteriaStr = newCriteriaText.trim() || 'Poor, Fair, Good, Excellent, Outstanding';
    }
    setQuestions([...questions, q]);
    setNewPromptText('');
    setNewCriteriaText('');
  };

  const handleRemoveQuestion = (id: string) => {
    setQuestions(questions.filter((q) => q.id !== id));
  };

  const handleEvaluate = async () => {
    if (!inputContext.trim()) {
      setErrorMessage('Please enter input context to evaluate.');
      return;
    }
    if (questions.length === 0) {
      setErrorMessage('Please add at least one decision question.');
      return;
    }

    setLoading(true);
    setErrorMessage(null);
    setEvaluationResult(null);

    try {
      const questionsPayload: Record<string, any> = {};
      for (const q of questions) {
        if (q.type === 'noul') {
          questionsPayload[q.id] = {
            type: 'noul',
            instructions: q.promptText,
          };
        } else if (q.type === 'choice') {
          const criteria: Record<string, string> = {};
          const pairs = q.choiceCriteriaStr ? q.choiceCriteriaStr.split(',') : [];
          if (pairs.length === 0) {
            criteria['optionA'] = 'Yes / Option A';
            criteria['optionB'] = 'No / Option B';
          } else {
            pairs.forEach((p, idx) => {
              const parts = p.split(':');
              const key = (parts[0] || `opt${idx}`).trim();
              const desc = (parts[1] || parts[0] || '').trim();
              criteria[key] = desc;
            });
          }
          questionsPayload[q.id] = {
            type: 'choice',
            instructions: q.promptText,
            criteria,
          };
        } else if (q.type === 'score') {
          const levels = q.scoreCriteriaStr
            ? q.scoreCriteriaStr.split(',').map((s) => s.trim()).filter(Boolean)
            : ['Low', 'Medium', 'High', 'Expert'];
          questionsPayload[q.id] = {
            type: 'score',
            instructions: q.promptText,
            criteria: levels,
          };
        }
      }

      const resp = await fetch('/api/decisions/evaluate', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          input: inputContext.trim(),
          questions: questionsPayload,
        }),
      });

      const data = await resp.json();
      if (!resp.ok) {
        throw new Error(data.error || `Evaluation failed with HTTP ${resp.status}`);
      }

      setEvaluationResult(data.decisions);
    } catch (err: any) {
      console.error('Decision evaluation error:', err);
      setErrorMessage(err.message || 'Failed to evaluate decisions.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="space-y-6 pb-20">
      {/* Top Banner */}
      <div className="glass-panel rounded-2xl p-5 md:p-6 border border-cyan-500/30 bg-gradient-to-r from-cyan-950/30 to-blue-950/20 shadow-[0_0_24px_rgba(0,229,255,0.08)]">
        <div className="flex flex-col md:flex-row items-start md:items-center justify-between gap-4">
          <div className="space-y-1">
            <div className="flex items-center gap-2">
              <span className="px-2.5 py-0.5 rounded-full bg-[#00E5FF]/15 text-[#00E5FF] font-mono-hud text-[10px] font-bold border border-[#00E5FF]/30">
                gemini-decision-1
              </span>
              <span className="text-slate-400 font-mono-hud text-xs">Decisions API (v1beta)</span>
            </div>
            <h2 className="text-xl font-display font-bold text-slate-100">Calibrated Rubrics & Binary Decisions</h2>
            <p className="text-sm text-slate-300 max-w-3xl">
              Evaluate complex contexts against multiple structured questions simultaneously with high-speed calibration and structured rationale.
            </p>
          </div>
          <button
            type="button"
            onClick={handleEvaluate}
            disabled={loading}
            className="px-6 py-3 rounded-xl bg-gradient-to-r from-[#00E5FF] to-[#2F8BFF] text-slate-950 font-display font-bold text-sm shadow-[0_0_20px_rgba(0,229,255,0.3)] hover:brightness-110 transition-all cursor-pointer disabled:opacity-50 flex items-center gap-2 shrink-0"
          >
            {loading ? (
              <>
                <RefreshCw className="w-4 h-4 animate-spin" />
                <span>Evaluating...</span>
              </>
            ) : (
              <>
                <Sparkles className="w-4 h-4" />
                <span>Run Evaluation</span>
              </>
            )}
          </button>
        </div>
      </div>

      {errorMessage && (
        <div className="p-4 rounded-xl bg-red-500/15 border border-red-500/40 text-red-200 text-sm flex items-center gap-3">
          <AlertCircle className="w-5 h-5 text-red-400 shrink-0" />
          <span>{errorMessage}</span>
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        {/* Left Column: Context & Question Builder */}
        <div className="lg:col-span-6 space-y-6">
          <div className="glass-panel rounded-2xl p-5 space-y-4 border border-cyan-500/20">
            <label className="block text-xs font-mono-hud font-bold tracking-wider text-cyan-300 uppercase">
              Shared Input Context
            </label>
            <textarea
              value={inputContext}
              onChange={(e) => setInputContext(e.target.value)}
              rows={5}
              placeholder="Enter context, code snippet, document abstract, or proposal to evaluate..."
              className="w-full bg-[#050E1E] border border-cyan-500/30 rounded-xl p-3 text-slate-200 text-sm focus:outline-none focus:border-[#00E5FF] focus:ring-1 focus:ring-[#00E5FF]"
            />
            <p className="text-xs text-slate-400">
              This input prefix is evaluated once across all decision questions.
            </p>
          </div>

          <div className="glass-panel rounded-2xl p-5 space-y-4 border border-cyan-500/20">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-mono-hud font-bold text-cyan-300 uppercase tracking-wider">
                Decision Questions ({questions.length})
              </h3>
            </div>

            <div className="space-y-3">
              {questions.map((q, idx) => (
                <div
                  key={q.id}
                  className="p-3.5 rounded-xl bg-[#050E1E]/90 border border-cyan-500/20 space-y-2"
                >
                  <div className="flex items-center justify-between">
                    <span className="px-2 py-0.5 rounded bg-cyan-500/10 text-cyan-300 font-mono-hud text-[10px] uppercase font-bold">
                      {q.type === 'noul' ? 'Yes / No Check' : q.type === 'choice' ? 'Categorization (Choice)' : 'Rubric Scoring'}
                    </span>
                    <button
                      type="button"
                      onClick={() => handleRemoveQuestion(q.id)}
                      className="text-slate-400 hover:text-red-400 transition-colors p-1 cursor-pointer"
                      title="Remove question"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                  <p className="text-sm font-medium text-slate-200">
                    {idx + 1}. {q.promptText}
                  </p>
                  {q.type === 'choice' && q.choiceCriteriaStr && (
                    <p className="text-xs text-slate-400 font-mono">Options: {q.choiceCriteriaStr}</p>
                  )}
                  {q.type === 'score' && q.scoreCriteriaStr && (
                    <p className="text-xs text-slate-400 font-mono">Levels: {q.scoreCriteriaStr}</p>
                  )}
                </div>
              ))}
            </div>

            {/* Add New Question Form */}
            <div className="pt-3 border-t border-cyan-500/15 space-y-3">
              <h4 className="text-xs font-mono-hud font-bold text-slate-300 uppercase">Add Decision Question</h4>
              <div className="grid grid-cols-3 gap-2">
                <button
                  type="button"
                  onClick={() => setNewQuestionType('noul')}
                  className={`py-2 px-3 rounded-xl font-mono-hud text-xs font-bold border transition-all cursor-pointer ${
                    newQuestionType === 'noul'
                      ? 'bg-[#00E5FF]/20 text-cyan-200 border-[#00E5FF]'
                      : 'bg-[#050E1E] text-slate-400 border-cyan-500/20'
                  }`}
                >
                  Yes / No
                </button>
                <button
                  type="button"
                  onClick={() => setNewQuestionType('choice')}
                  className={`py-2 px-3 rounded-xl font-mono-hud text-xs font-bold border transition-all cursor-pointer ${
                    newQuestionType === 'choice'
                      ? 'bg-[#00E5FF]/20 text-cyan-200 border-[#00E5FF]'
                      : 'bg-[#050E1E] text-slate-400 border-cyan-500/20'
                  }`}
                >
                  Choice
                </button>
                <button
                  type="button"
                  onClick={() => setNewQuestionType('score')}
                  className={`py-2 px-3 rounded-xl font-mono-hud text-xs font-bold border transition-all cursor-pointer ${
                    newQuestionType === 'score'
                      ? 'bg-[#00E5FF]/20 text-cyan-200 border-[#00E5FF]'
                      : 'bg-[#050E1E] text-slate-400 border-cyan-500/20'
                  }`}
                >
                  Score
                </button>
              </div>

              <input
                type="text"
                value={newPromptText}
                onChange={(e) => setNewPromptText(e.target.value)}
                placeholder="Enter decision instruction or prompt..."
                className="w-full bg-[#050E1E] border border-cyan-500/30 rounded-xl p-2.5 text-slate-200 text-sm focus:outline-none focus:border-[#00E5FF]"
              />

              {newQuestionType === 'choice' && (
                <input
                  type="text"
                  value={newCriteriaText}
                  onChange={(e) => setNewCriteriaText(e.target.value)}
                  placeholder="Categories (e.g., bug: Code Bug, feature: New Feature)"
                  className="w-full bg-[#050E1E] border border-cyan-500/30 rounded-xl p-2.5 text-slate-200 text-xs font-mono focus:outline-none focus:border-[#00E5FF]"
                />
              )}

              {newQuestionType === 'score' && (
                <input
                  type="text"
                  value={newCriteriaText}
                  onChange={(e) => setNewCriteriaText(e.target.value)}
                  placeholder="Rubric levels comma separated (e.g., Poor, Fair, Good, Excellent)"
                  className="w-full bg-[#050E1E] border border-cyan-500/30 rounded-xl p-2.5 text-slate-200 text-xs font-mono focus:outline-none focus:border-[#00E5FF]"
                />
              )}

              <button
                type="button"
                onClick={handleAddQuestion}
                className="w-full py-2.5 rounded-xl bg-cyan-500/20 hover:bg-cyan-500/30 border border-cyan-500/40 text-cyan-200 font-mono-hud text-xs font-bold flex items-center justify-center gap-2 cursor-pointer transition-colors"
              >
                <Plus className="w-4 h-4" />
                <span>Add Question to Evaluation Suite</span>
              </button>
            </div>
          </div>
        </div>

        {/* Right Column: Evaluation Results */}
        <div className="lg:col-span-6 space-y-6">
          <div className="glass-panel rounded-2xl p-5 space-y-4 min-h-[500px] flex flex-col border border-cyan-500/20">
            <div className="flex items-center justify-between border-b border-cyan-500/15 pb-3">
              <h3 className="text-sm font-mono-hud font-bold text-cyan-300 uppercase tracking-wider flex items-center gap-2">
                <ShieldCheck className="w-4 h-4 text-[#00E5FF]" />
                <span>Evaluation Results</span>
              </h3>
              {evaluationResult && (
                <span className="px-2.5 py-0.5 rounded bg-emerald-500/15 text-emerald-300 font-mono-hud text-[10px] font-bold border border-emerald-500/30">
                  Evaluated Successfully
                </span>
              )}
            </div>

            {loading && (
              <div className="flex-1 flex flex-col items-center justify-center py-16 space-y-4 text-center">
                <RefreshCw className="w-8 h-8 text-[#00E5FF] animate-spin" />
                <p className="font-mono-hud text-sm text-slate-300">Evaluating decisions via Gemini Decision 1...</p>
              </div>
            )}

            {!loading && !evaluationResult && (
              <div className="flex-1 flex flex-col items-center justify-center py-16 space-y-3 text-center text-slate-400">
                <HelpCircle className="w-10 h-10 text-cyan-500/40" />
                <p className="text-sm">Configure your context and questions, then click Run Evaluation.</p>
              </div>
            )}

            {!loading && evaluationResult && evaluationResult.answers && (
              <div className="flex-1 space-y-4 overflow-y-auto max-h-[600px] pr-1">
                {Object.entries(evaluationResult.answers).map(([qId, ans]: [string, any]) => {
                  const originalQ = questions.find((item) => item.id === qId);
                  return (
                    <div key={qId} className="p-4 rounded-xl bg-[#050E1E] border border-cyan-500/30 space-y-2">
                      <div className="flex items-center justify-between">
                        <span className="text-xs font-mono-hud text-cyan-400 font-bold">
                          Question ID: {qId}
                        </span>
                        <span className="px-2 py-0.5 rounded bg-[#00E5FF]/20 text-cyan-200 font-mono-hud text-xs font-bold">
                          {ans.answer !== undefined ? String(ans.answer).toUpperCase() : ans.choice || ans.score}
                        </span>
                      </div>

                      {originalQ && (
                        <p className="text-xs text-slate-300 font-medium">
                          <span className="text-slate-400">Prompt:</span> {originalQ.promptText}
                        </p>
                      )}

                      {ans.rationale && (
                        <div className="p-2.5 rounded-lg bg-black/40 border border-cyan-500/15 text-xs text-slate-200">
                          <span className="text-cyan-300 font-bold">Rationale:</span> {ans.rationale}
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>
            )}

            {!loading && evaluationResult && !evaluationResult.answers && (
              <div className="p-4 rounded-xl bg-[#050E1E] font-mono text-xs text-cyan-200 overflow-x-auto">
                <pre>{JSON.stringify(evaluationResult, null, 2)}</pre>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
