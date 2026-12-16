import { WorkflowEntrypoint } from 'cloudflare:workers';
import { runAgentTaskWorkflow } from '../src/runtime/agent-task-workflow.mjs';

/** Cloudflare durable workflow entrypoint. */
export class NexusAgentWorkflow extends WorkflowEntrypoint {
  async run(event, step) {
    const supplied = event?.payload && typeof event.payload === 'object' ? event.payload : {};
    const logicalTaskId = typeof supplied.__nexusTaskId === 'string' ? supplied.__nexusTaskId : event?.instanceId;
    const { __nexusTaskId: _reserved, ...taskPayload } = supplied;
    return runAgentTaskWorkflow(taskPayload, this.env, step, { taskId: logicalTaskId, workflowInstanceId: event?.instanceId || logicalTaskId });
  }
}

export { NexusControlPlane } from './nexus-control-plane.js';
