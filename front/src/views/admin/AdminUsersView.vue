<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import AdminPageShell from '@/components/admin/AdminPageShell.vue'
import AdminTablePager from '@/components/admin/AdminTablePager.vue'
import { useAdminTable } from '@/composables/useAdminTable'
import { useActionPermission } from '@/composables/useActionPermission'
import { useOrgOptions } from '@/composables/useOrgOptions'
import { assignableRoles, createUser, deleteUser, updateUser, updateUserStatus, userDetail, userPage } from '@/api/system'
import type {
  AssignableRoleVO,
  UserCreateRequest,
  UserRoleAssignmentRequest,
  UserRoleScopeConfigItem,
  UserUpdateRequest,
  UserVO,
} from '@/types/system'

interface RoleAssignmentFormRow {
  roleId?: number
  scopeKeys: string[]
}

interface ScopeOptionEntry {
  key: string
  label: string
  scope: UserRoleScopeConfigItem
}

const { can } = useActionPermission()
const { options: orgOptions, loadOrgOptions } = useOrgOptions()

const table = useAdminTable<UserVO, { current: number; size: number; keyword: string; status?: number; orgId?: number }>(
  { current: 1, size: 10, keyword: '', status: undefined, orgId: undefined },
  (query) => userPage(query),
)

const detailVisible = ref(false)
const detail = ref<UserVO | null>(null)

const editVisible = ref(false)
const editingId = ref<number | null>(null)
const saving = ref(false)
const assignableLoading = ref(false)
const formRef = ref<FormInstance>()

const assignableRoleList = ref<AssignableRoleVO[]>([])

const form = reactive({
  username: '',
  password: '',
  nickname: '',
  phone: '',
  email: '',
  orgId: undefined as number | undefined,
  status: 1,
  roleAssignments: [] as RoleAssignmentFormRow[],
})

const formRules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 4, max: 32, message: '用户名长度需为 4-32 位', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    { min: 8, max: 64, message: '密码长度需为 8-64 位', trigger: 'blur' },
  ],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  orgId: [{ required: true, message: '请选择组织', trigger: 'change' }],
}

const orgLabelMap = computed(() => {
  const map = new Map<number, string>()
  orgOptions.value.forEach((item) => map.set(item.value, item.label))
  return map
})

const assignableRoleMap = computed(() => {
  const map = new Map<number, AssignableRoleVO>()
  assignableRoleList.value.forEach((item) => map.set(item.roleId, item))
  return map
})

const selectedRoleIds = computed(() => {
  return form.roleAssignments.map((item) => item.roleId).filter((id): id is number => typeof id === 'number')
})

function scopeKey(scope: UserRoleScopeConfigItem) {
  return `${scope.scopeType}:${scope.scopeRefId ?? ''}`
}

function parseScopeKey(roleId: number, key: string): UserRoleScopeConfigItem | null {
  const role = assignableRoleMap.value.get(roleId)
  if (!role) return null
  const hit = (role.scopeOptions || []).find((item) => scopeKey(item) === key)
  return hit ? { scopeType: hit.scopeType, scopeRefId: hit.scopeRefId ?? null } : null
}

function formatScope(scope: UserRoleScopeConfigItem) {
  if (scope.scopeRefId == null) {
    return scope.scopeType
  }
  const org = orgLabelMap.value.get(scope.scopeRefId) || `组织#${scope.scopeRefId}`
  return `${scope.scopeType} / ${org}`
}

function roleLabel(role: AssignableRoleVO) {
  return `${role.roleName} (${role.roleCode})`
}

function getScopeOptionsByRoleId(roleId?: number): ScopeOptionEntry[] {
  if (!roleId) return []
  const role = assignableRoleMap.value.get(roleId)
  if (!role) return []
  return (role.scopeOptions || []).map((scope) => ({
    key: scopeKey(scope),
    label: formatScope(scope),
    scope,
  }))
}

function newRoleAssignmentRow(): RoleAssignmentFormRow {
  return {
    roleId: undefined,
    scopeKeys: [],
  }
}

function resetForm() {
  editingId.value = null
  form.username = ''
  form.password = ''
  form.nickname = ''
  form.phone = ''
  form.email = ''
  form.orgId = undefined
  form.status = 1
  form.roleAssignments = [newRoleAssignmentRow()]
}

function addRoleAssignmentRow() {
  form.roleAssignments.push(newRoleAssignmentRow())
}

function removeRoleAssignmentRow(index: number) {
  form.roleAssignments.splice(index, 1)
  if (!form.roleAssignments.length) {
    form.roleAssignments = [newRoleAssignmentRow()]
  }
}

function onRoleChanged(index: number) {
  const row = form.roleAssignments[index]
  if (!row) return
  const options = getScopeOptionsByRoleId(row.roleId)
  const optionKeySet = new Set(options.map((item) => item.key))
  row.scopeKeys = row.scopeKeys.filter((key) => optionKeySet.has(key))
  if (!row.scopeKeys.length && options.length) {
    row.scopeKeys = [options[0].key]
  }
}

function normalizeRoleAssignmentRows() {
  form.roleAssignments = form.roleAssignments.map((row) => {
    const options = getScopeOptionsByRoleId(row.roleId)
    const optionKeySet = new Set(options.map((item) => item.key))
    const validKeys = row.scopeKeys.filter((key) => optionKeySet.has(key))
    return {
      roleId: row.roleId,
      scopeKeys: validKeys,
    }
  })
  if (!form.roleAssignments.length) {
    form.roleAssignments = [newRoleAssignmentRow()]
  }
}

function roleDisabled(roleId: number, rowIndex: number) {
  return selectedRoleIds.value.some((id, idx) => id === roleId && idx !== rowIndex)
}

async function loadAssignableRoles(targetOrgId?: number) {
  assignableLoading.value = true
  try {
    const res = await assignableRoles(targetOrgId)
    assignableRoleList.value = Array.isArray(res.data) ? res.data : []
  } catch {
    assignableRoleList.value = []
  } finally {
    assignableLoading.value = false
    normalizeRoleAssignmentRows()
  }
}

function applyRoleAssignmentsFromUser(user: UserVO) {
  const source = Array.isArray(user.roleAssignments) && user.roleAssignments.length
    ? user.roleAssignments
    : (user.roleIds || []).map((roleId) => ({ roleId, scopeConfigs: [] as UserRoleScopeConfigItem[] }))

  const rows: RoleAssignmentFormRow[] = source.map((assignment) => {
    const keys = (assignment.scopeConfigs || [])
      .map((scope) => scopeKey(scope))
      .filter((key, idx, arr) => arr.indexOf(key) === idx)
    return {
      roleId: assignment.roleId,
      scopeKeys: keys,
    }
  })

  form.roleAssignments = rows.length ? rows : [newRoleAssignmentRow()]
  normalizeRoleAssignmentRows()
}

function buildRoleAssignmentPayload(): UserRoleAssignmentRequest[] | null {
  if (!form.roleAssignments.length) {
    ElMessage.warning('请至少添加一条角色分配')
    return null
  }

  const payload: UserRoleAssignmentRequest[] = []
  const seenRoleIds = new Set<number>()

  for (const row of form.roleAssignments) {
    if (!row.roleId) {
      ElMessage.warning('请为每条分配选择角色')
      return null
    }
    if (seenRoleIds.has(row.roleId)) {
      ElMessage.warning('不允许重复分配同一角色')
      return null
    }
    seenRoleIds.add(row.roleId)

    if (!row.scopeKeys.length) {
      ElMessage.warning('请为每个角色选择数据范围')
      return null
    }

    const scopes: UserRoleScopeConfigItem[] = []
    for (const key of row.scopeKeys) {
      const scope = parseScopeKey(row.roleId, key)
      if (!scope) {
        ElMessage.warning('角色范围选择无效，请重新选择')
        return null
      }
      scopes.push(scope)
    }

    payload.push({
      roleId: row.roleId,
      scopeConfigs: scopes,
    })
  }

  return payload
}

async function openDetail(id: number) {
  const res = await userDetail(id)
  detail.value = res.data
  detailVisible.value = true
}

async function openCreate() {
  resetForm()
  editVisible.value = true
  await loadAssignableRoles(form.orgId)
}

async function openEdit(id: number) {
  resetForm()
  const res = await userDetail(id)
  const row = res.data
  editingId.value = row.id
  form.username = row.username
  form.nickname = row.nickname
  form.phone = row.phone || ''
  form.email = row.email || ''
  form.orgId = row.orgId
  form.status = row.status
  await loadAssignableRoles(row.orgId)
  applyRoleAssignmentsFromUser(row)
  editVisible.value = true
}

async function onOrgChanged(orgId?: number) {
  await loadAssignableRoles(orgId)
}

async function submitForm() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  const roleAssignments = buildRoleAssignmentPayload()
  if (!roleAssignments) return
  const roleIds = roleAssignments.map((item) => item.roleId)

  saving.value = true
  try {
    if (editingId.value) {
      const payload: UserUpdateRequest = {
        id: editingId.value,
        nickname: form.nickname.trim(),
        phone: form.phone.trim() || undefined,
        email: form.email.trim() || undefined,
        orgId: form.orgId!,
        status: form.status,
        roleIds,
        roleAssignments,
      }
      await updateUser(payload)
      ElMessage.success('用户更新成功')
    } else {
      const payload: UserCreateRequest = {
        username: form.username.trim(),
        password: form.password.trim(),
        nickname: form.nickname.trim(),
        phone: form.phone.trim() || undefined,
        email: form.email.trim() || undefined,
        orgId: form.orgId!,
        status: form.status,
        roleIds,
        roleAssignments,
      }
      await createUser(payload)
      ElMessage.success('用户创建成功')
    }
    editVisible.value = false
    await table.load()
  } finally {
    saving.value = false
  }
}

async function handleDelete(id: number) {
  await ElMessageBox.confirm('确认删除该用户吗？', '提示', { type: 'warning' })
  await deleteUser(id)
  ElMessage.success('已删除')
  await table.load()
}

async function toggleStatus(row: UserVO) {
  const nextStatus = row.status === 1 ? 0 : 1
  await updateUserStatus(row.id, nextStatus)
  ElMessage.success('状态更新成功')
  await table.load()
}

onMounted(async () => {
  await Promise.all([table.load(), loadOrgOptions()])
})
</script>

<template>
  <AdminPageShell title="用户管理" description="管理用户信息、角色分配与数据范围授权。">
    <div class="liquid-glass rounded-3xl p-4 md:p-5 space-y-4">
      <el-form inline>
        <el-form-item>
          <el-input v-model="table.query.keyword" placeholder="用户名 / 昵称" clearable />
        </el-form-item>
        <el-form-item>
          <el-select v-model="table.query.status" placeholder="状态" clearable style="width: 140px">
            <el-option label="启用" :value="1" />
            <el-option label="禁用" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-select v-model="table.query.orgId" filterable clearable placeholder="组织" style="width: 240px">
            <el-option v-for="item in orgOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="table.search">查询</el-button>
          <el-button @click="table.resetQuery(); table.search()">重置</el-button>
          <el-button v-if="can('sys:user:create')" type="success" @click="openCreate">新建用户</el-button>
        </el-form-item>
      </el-form>

      <el-alert v-if="table.error.value" type="error" :closable="false" :title="table.error.value" />

      <el-table :data="table.records.value" v-loading="table.loading.value" row-key="id" border class="admin-table">
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="username" label="用户名" width="160" />
        <el-table-column prop="nickname" label="昵称" width="160" />
        <el-table-column prop="orgName" label="组织" min-width="220" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="scope">
            <el-tag :type="scope.row.status === 1 ? 'success' : 'danger'">{{ scope.row.status === 1 ? '启用' : '禁用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="roleCodes" label="角色" min-width="240" show-overflow-tooltip>
          <template #default="scope">{{ (scope.row.roleCodes || []).join(', ') }}</template>
        </el-table-column>
        <el-table-column label="操作" width="340" fixed="right">
          <template #default="scope">
            <el-space wrap>
              <el-button size="small" @click="openDetail(scope.row.id)">详情</el-button>
              <el-button v-if="can('sys:user:update')" size="small" type="primary" @click="openEdit(scope.row.id)">编辑</el-button>
              <el-button v-if="can('sys:user:update')" size="small" @click="toggleStatus(scope.row)">
                {{ scope.row.status === 1 ? '禁用' : '启用' }}
              </el-button>
              <el-button v-if="can('sys:user:delete')" size="small" type="danger" @click="handleDelete(scope.row.id)">删除</el-button>
            </el-space>
          </template>
        </el-table-column>
      </el-table>

      <AdminTablePager
        :current="table.query.current"
        :size="table.query.size"
        :total="table.total.value"
        @update:current="table.changePage"
        @update:size="(s) => { table.query.size = s; table.search() }"
      />
    </div>

    <el-drawer v-model="detailVisible" title="用户详情" size="44%">
      <div class="space-y-2 text-sm" v-if="detail">
        <p><strong>ID:</strong> {{ detail.id }}</p>
        <p><strong>用户名：</strong> {{ detail.username }}</p>
        <p><strong>昵称：</strong> {{ detail.nickname }}</p>
        <p><strong>手机号：</strong> {{ detail.phone || '-' }}</p>
        <p><strong>邮箱：</strong> {{ detail.email || '-' }}</p>
        <p><strong>组织：</strong> {{ detail.orgName || detail.orgId }}</p>
        <p><strong>角色编码：</strong> {{ (detail.roleCodes || []).join(', ') || '-' }}</p>
        <div>
          <p><strong>角色范围：</strong></p>
          <div class="flex flex-wrap gap-2 mt-1">
            <el-tag
              v-for="assignment in detail.roleAssignments || []"
              :key="`assign-${assignment.roleId}`"
              size="small"
              type="info"
              effect="plain"
            >
              {{ assignment.roleId }}:
              {{
                (assignment.scopeConfigs || []).map((scope) => formatScope(scope)).join(' | ')
              }}
            </el-tag>
            <span v-if="!(detail.roleAssignments || []).length">-</span>
          </div>
        </div>
      </div>
    </el-drawer>

    <el-dialog v-model="editVisible" :title="editingId ? '编辑用户' : '新建用户'" width="900px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="130px">
        <el-form-item v-if="!editingId" label="用户名" prop="username">
          <el-input v-model="form.username" />
        </el-form-item>
        <el-form-item v-if="!editingId" label="初始密码" prop="password">
          <el-input v-model="form.password" type="password" show-password />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="form.email" />
        </el-form-item>
        <el-form-item label="组织" prop="orgId">
          <el-select v-model="form.orgId" filterable style="width: 100%" @change="onOrgChanged">
            <el-option v-for="item in orgOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" style="width: 200px">
            <el-option label="启用" :value="1" />
            <el-option label="禁用" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item label="角色分配">
          <div class="w-full space-y-3" v-loading="assignableLoading">
            <div
              v-for="(assignment, index) in form.roleAssignments"
              :key="`assign-row-${index}`"
              class="grid grid-cols-12 gap-2 items-start rounded-2xl border border-white/15 p-3 bg-white/5"
            >
              <div class="col-span-4">
                <el-select v-model="assignment.roleId" filterable style="width: 100%" @change="onRoleChanged(index)">
                  <el-option
                    v-for="role in assignableRoleList"
                    :key="role.roleId"
                    :label="roleLabel(role)"
                    :value="role.roleId"
                    :disabled="roleDisabled(role.roleId, index)"
                  />
                </el-select>
              </div>
              <div class="col-span-7">
                <el-select
                  v-model="assignment.scopeKeys"
                  multiple
                  filterable
                  clearable
                  style="width: 100%"
                  :disabled="!assignment.roleId"
                >
                  <el-option
                    v-for="scope in getScopeOptionsByRoleId(assignment.roleId)"
                    :key="scope.key"
                    :label="scope.label"
                    :value="scope.key"
                  />
                </el-select>
              </div>
              <div class="col-span-1 text-right">
                <el-button text type="danger" @click="removeRoleAssignmentRow(index)">移除</el-button>
              </div>
            </div>
            <div>
              <el-button type="primary" plain @click="addRoleAssignmentRow">新增角色</el-button>
            </div>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </AdminPageShell>
</template>

<style scoped>
:deep(.admin-table .el-table__cell) {
  background: rgba(8, 18, 32, 0.46);
  color: #f5f7fa;
}

:deep(.admin-table .el-table__header .el-table__cell) {
  background: rgba(8, 18, 32, 0.72);
  color: rgba(255, 255, 255, 0.8);
}
</style>
