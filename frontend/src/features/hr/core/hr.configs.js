const departments = { url: '/api/hr/departments', label: 'name', value: 'id' };
const employees = { url: '/api/hr/employees', label: 'fullName', value: 'id' };
const grades = { url: '/api/hr/grades', label: 'name', value: 'id' };
const ous = { url: '/api/org/operating-units', label: 'name', value: 'id' };

export const DEPARTMENTS = {
  title: 'Departments',
  endpoint: '/api/hr/departments',
  managePerm: 'HR.MANAGE',
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'nameAr', label: 'Arabic name', hideInList: true },
    { key: 'parentId', label: 'Parent department', type: 'select', options: departments },
    { key: 'managerEmployeeId', label: 'Head of department', type: 'select', options: employees },
    { key: 'operatingUnitId', label: 'Operating unit', type: 'select', options: ous, hideInList: true },
    { key: 'costCentre', label: 'Cost centre' },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};

export const JOBS = {
  title: 'Jobs',
  endpoint: '/api/hr/jobs',
  managePerm: 'HR.MANAGE',
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'nameAr', label: 'Arabic name', hideInList: true },
    { key: 'gradeId', label: 'Grade', type: 'select', options: grades },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};

export const GRADES = {
  title: 'Grades',
  endpoint: '/api/hr/grades',
  managePerm: 'HR.MANAGE',
  fields: [
    { key: 'code', label: 'Code', required: true, readonlyOnEdit: true },
    { key: 'name', label: 'Name', required: true },
    { key: 'minSalary', label: 'Min basic salary', type: 'number', amount: true, required: true, default: 0 },
    { key: 'maxSalary', label: 'Max basic salary', type: 'number', amount: true, required: true, default: 0 },
    { key: 'isActive', label: 'Active', type: 'checkbox', default: true },
  ],
};
